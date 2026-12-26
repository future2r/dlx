package name.ulbricht.dlx.ui.view.editor;

import static java.util.Objects.requireNonNull;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.compiler.CompiledProgram;
import name.ulbricht.dlx.asm.compiler.Compiler;
import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.asm.linker.LinkedProgram;
import name.ulbricht.dlx.asm.linker.Linker;
import name.ulbricht.dlx.asm.parser.ParsedProgram;
import name.ulbricht.dlx.asm.parser.Parser;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.problems.SourceOrigin;

/// View model for the editor view.
///
/// Owns the source-text pipeline for one tab: source -> [Linker] ->
/// [ParsedProgram] -> [CompiledProgram] (on demand). The source is linked and parsed again whenever the
/// source text or the file path changes; the workspace's [BufferProvider]
/// additionally triggers re-links when an open included file is edited.
///
/// For programs that pull in other files via `.include`, the linker produces
/// one [name.ulbricht.dlx.asm.linker.SourceUnit] per included file. Each
/// non-master unit is published as a virtual [SourceOrigin] via
/// [#includedOriginsProperty] so the problems view can group its errors and so
/// the main controller can open the file on demand.
public final class EditorViewModel implements SourceOrigin {

    /// A check of the file that has not been evaluated yet.
    ///
    /// @param reading    the reading of the file
    /// @param version    the file version when the reading began
    /// @param reader     runs the reading of the file
    /// @param uiExecutor runs the changes of this view model
    private record Check(FutureTask<FileState> reading, int version, Executor reader, Executor uiExecutor) {
    }

    /// How long saving waits until a check has closed the file, which Windows does not replace before.
    private static final Duration READING_LIMIT = Duration.ofSeconds(10);

    private static final AtomicInteger UNTITLED_COUNTER = new AtomicInteger();

    private final UUID programId = UUID.randomUUID();
    private final int untitledNumber = UNTITLED_COUNTER.incrementAndGet();

    private final ReadOnlyObjectWrapper<Path> file = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper name = new ReadOnlyStringWrapper();

    private final StringProperty source = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper dirty = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper changedOnDisk = new ReadOnlyBooleanWrapper();
    // The content of the file as this editor knows it, from loading or saving it, or the text of a new
    // program. Another source is modified; another content on the disk comes from another program.
    // `null` if the content cannot be read.
    private String knownContent;
    // The bytes of a file that cannot be read as text, if the user kept the source nevertheless
    private byte[] keptBytes;
    // The canonical path of the file, or `null` without a file
    private Path canonicalFile;
    // Whether the file was deleted, so that its source exists only in this editor
    private boolean missing;
    // Counts how often this editor loaded, saved or accepted the file: what was read before is outdated
    private int fileVersion;
    // The running check of the file, or `null`, and whether to check it once more afterwards
    private Check check;
    private boolean checkAgain;
    // Whether the diagnostics contain everything the compiler finds in the linked program, and those
    // of them that only a check without compiling has found
    private boolean compilerFinished;
    private List<Diagnostic> checkDiagnostics = List.of();

    private final ObservableList<Diagnostic> modifiableDiagnostics = FXCollections.observableArrayList();
    // Source-attributed view used by SourceOrigin.diagnosticsProperty: only
    // entries whose sourceId matches this editor's own programId. Each
    // IncludedFileOrigin exposes a similar filtered view for its included
    // unit, so the problems view groups every error under exactly one source.
    private final ReadOnlyListWrapper<Diagnostic> diagnostics = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(
                    new FilteredList<>(this.modifiableDiagnostics, d -> this.programId.equals(d.sourceId()))));

    private final ReadOnlyObjectWrapper<ParsedProgram> parsedProgram = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<CompiledProgram> compiledProgram = new ReadOnlyObjectWrapper<>();

    private final ObservableList<SourceOrigin> modifiableIncludedOrigins = FXCollections.observableArrayList();
    private final ReadOnlyListWrapper<SourceOrigin> includedOrigins = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(this.modifiableIncludedOrigins));

    private BufferProvider bufferProvider = BufferProvider.NONE;
    private final IncludeCheck includeCheck = new IncludeCheck(
            path -> this.bufferProvider.sourceFor(path).isPresent(), this::refresh);

    /// Creates a new editor view model instance. The buffer provider defaults
    /// to [BufferProvider#NONE]; callers that want cross-tab live-buffer
    /// resolution should call [#setBufferProvider] before setting the source.
    public EditorViewModel() {
        this.name.bind(this.file.map(f -> f.getFileName().toString())
                .orElse(Messages.getString("editor.title.untitled") + "-" + this.untitledNumber));
        this.source.subscribe(this::relink);
        this.file.subscribe(this::relink);
    }

    @Override
    public UUID id() {
        return this.programId;
    }

    @Override
    public ReadOnlyStringProperty nameProperty() {
        return this.name.getReadOnlyProperty();
    }

    /// {@return the display name of this editor (file name or "Untitled")}
    @Override
    public String getName() {
        return nameProperty().get();
    }

    @Override
    public Optional<Path> path() {
        return Optional.ofNullable(getFile());
    }

    @Override
    public Optional<Path> canonicalPath() {
        return Optional.ofNullable(this.canonicalFile);
    }

    /// {@return whether this editor has the given file open}
    ///
    /// @param canonical the canonical path of the file. While the folder of the file is out of
    ///                  reach, that is its absolute path, which can differ from [#canonicalPath].
    public boolean hasFile(final Path canonical) {
        return getFile() != null && (canonical.equals(this.canonicalFile)
                || canonical.equals(getFile().toAbsolutePath().normalize()));
    }

    /// {@return a read-only property representing the currently loaded file, or
    /// `null` if no file is loaded}
    public ReadOnlyObjectProperty<Path> fileProperty() {
        return this.file.getReadOnlyProperty();
    }

    /// {@return the currently loaded file, or `null` if no file is loaded}
    public Path getFile() {
        return fileProperty().get();
    }

    /// {@return a property representing the source code}
    public StringProperty sourceProperty() {
        return this.source;
    }

    /// {@return the source code}
    public String getSource() {
        return sourceProperty().get();
    }

    /// Sets the source code.
    ///
    /// @param source the new source code
    void setSource(final String source) {
        this.source.set(source);
    }

    /// Replaces the buffer provider used during include resolution. Should be
    /// called by the main controller right after construction, before the
    /// first source text is loaded.
    ///
    /// @param bufferProvider the new provider; must not be null
    public void setBufferProvider(final BufferProvider bufferProvider) {
        this.bufferProvider = requireNonNull(bufferProvider, "bufferProvider must not be null");
    }

    /// {@return a read-only property indicating whether the current file has
    /// unsaved changes}
    public ReadOnlyBooleanProperty dirtyProperty() {
        return this.dirty.getReadOnlyProperty();
    }

    /// {@return whether the current file has unsaved changes}
    public boolean isDirty() {
        return dirtyProperty().get();
    }

    /// {@return a read-only property representing the diagnostics produced during
    /// linking, parsing, and compilation that originate from this editor's
    /// own source. Diagnostics from included files are exposed separately via
    /// each [IncludedFileOrigin] in [#includedOriginsProperty].}
    @Override
    public ReadOnlyListProperty<Diagnostic> diagnosticsProperty() {
        return this.diagnostics.getReadOnlyProperty();
    }

    /// {@return the list of diagnostics produced during linking, parsing, and
    /// compilation, filtered to only those originating from this editor's own
    /// source.}
    public ObservableList<Diagnostic> getDiagnostics() {
        return diagnosticsProperty().get();
    }

    /// {@return a read-only property representing the parsed program, or `null` if
    /// there is none}
    public ReadOnlyObjectProperty<ParsedProgram> parsedProgramProperty() {
        return this.parsedProgram.getReadOnlyProperty();
    }

    /// {@return the parsed program, or `null` if there is none}
    public ParsedProgram getParsedProgram() {
        return parsedProgramProperty().get();
    }

    /// {@return a read-only property representing the compiled program, or `null`
    /// if there is none}
    public ReadOnlyObjectProperty<CompiledProgram> compiledProgramProperty() {
        return this.compiledProgram.getReadOnlyProperty();
    }

    /// {@return the compiled program, or `null` if there is none}
    public CompiledProgram getCompiledProgram() {
        return compiledProgramProperty().get();
    }

    /// {@return a read-only property listing virtual source origins for every
    /// file this editor's master includes (transitively). Empty when the
    /// program has no `.include` directives.}
    public ReadOnlyListProperty<SourceOrigin> includedOriginsProperty() {
        return this.includedOrigins.getReadOnlyProperty();
    }

    /// Forces a re-link with the current source, file, and buffer provider.
    /// Called by the workspace when the source of an included file changes in
    /// another editor.
    public void refresh() {
        relink();
    }

    /// {@return whether this editor's program depends on a certain file: it includes
    /// the file, directly or through another included file, or it has an include that
    /// could not be resolved and may be this file}
    ///
    /// @param isFile tells whether a canonical path belongs to the file to look for
    public boolean dependsOn(final Predicate<Path> isFile) {
        return this.modifiableDiagnostics.stream().anyMatch(d -> d.stage() == Diagnostic.Stage.LINKING)
                || includes(isFile);
    }

    /// {@return whether this editor's program includes a certain file, directly or through another
    /// included file}
    ///
    /// @param isFile tells whether a canonical path belongs to the file to look for
    public boolean includes(final Predicate<Path> isFile) {
        return this.modifiableIncludedOrigins.stream()
                .flatMap(origin -> origin.canonicalPath().stream())
                .anyMatch(isFile);
    }

    private void relink() {
        this.modifiableDiagnostics.clear();
        this.compilerFinished = false;
        this.checkDiagnostics = List.of();
        this.compiledProgram.set(null);

        final var src = this.source.get();
        if (src == null) {
            this.parsedProgram.set(null);
            this.modifiableIncludedOrigins.clear();
            this.includeCheck.setFiles(Map.of());
            return;
        }

        final var linked = new Linker().link(this.programId, getFile(), src, this.bufferProvider);
        this.modifiableDiagnostics.addAll(linked.diagnostics());
        this.includeCheck.setFiles(linked.includedFiles());
        rebuildIncludedOrigins(linked);

        final var parsed = new Parser().parse(linked);
        this.modifiableDiagnostics.addAll(parsed.diagnostics());
        this.parsedProgram.set(parsed);
    }

    private void rebuildIncludedOrigins(final LinkedProgram linked) {
        final var newOrigins = linked.units().stream()
                .filter(unit -> !this.programId.equals(unit.id()))
                .map(unit -> (SourceOrigin) new IncludedFileOrigin(unit, this.modifiableDiagnostics))
                .toList();
        this.modifiableIncludedOrigins.setAll(newOrigins);
    }

    /// Creates a new file with example source code. It counts as unchanged until the user
    /// edits it.
    void newFile() throws IOException {
        final var fileName = "example.s";
        final String example;
        try (var in = getClass().getResourceAsStream(fileName)) {
            if (in == null) {
                throw new FileNotFoundException(fileName);
            }
            example = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        this.setSource(example);
        this.dirty.set(false);
        this.canonicalFile = null;
        this.file.set(null);
        this.knownContent = example;
        this.fileVersion++;
    }

    /// Loads the content of the specified file into the editor.
    ///
    /// @param fileToLoad the file to load
    void loadFile(final Path fileToLoad) throws IOException {
        requireNonNull(fileToLoad);

        showContent(SourceFile.read(fileToLoad));
        this.canonicalFile = SourceFile.canonicalPath(fileToLoad);
        this.file.set(fileToLoad);
    }

    private void showContent(final String content) {
        this.setSource(content);
        this.missing = false;
        this.dirty.set(false);
        this.knownContent = content;
        this.changedOnDisk.set(false);
        this.fileVersion++;
    }

    /// {@return a read-only property indicating whether another program changed the file
    /// and the user has not decided yet which content to keep}
    public ReadOnlyBooleanProperty changedOnDiskProperty() {
        return this.changedOnDisk.getReadOnlyProperty();
    }

    /// {@return whether another program changed the file and the user has not decided
    /// yet which content to keep}
    public boolean isChangedOnDisk() {
        return changedOnDiskProperty().get();
    }

    /// Looks whether another program changed or deleted the file. Without unsaved
    /// changes, a changed file is loaded again; otherwise [#changedOnDiskProperty] asks
    /// for a decision. The source of a deleted file exists only in this editor and
    /// therefore counts as modified until the file exists again.
    ///
    /// @param reader     runs the reading of the file, which can take a long time
    /// @param uiExecutor runs the changes of this view model
    public void checkFile(final Executor reader, final Executor uiExecutor) {
        final var current = getFile();
        if (current == null) {
            return;
        }
        // A file that does not answer must not collect more and more waiting threads
        if (this.check != null) {
            this.checkAgain = true;
            return;
        }

        final var started = new Check(new FutureTask<>(() -> FileState.read(current)), this.fileVersion,
                reader, uiExecutor);
        this.check = started;
        reader.execute(() -> {
            started.reading().run();
            uiExecutor.execute(() -> evaluate(started));
        });
    }

    /// Looks whether another program changed, deleted or created files that this program includes
    /// and that are not open in an editor. If so, the program is linked again.
    ///
    /// @param reader     runs the reading of the files, which can take a long time
    /// @param uiExecutor runs the changes of this view model
    public void checkIncludes(final Executor reader, final Executor uiExecutor) {
        this.includeCheck.start(reader, uiExecutor);
    }

    /// Waits for a running check of the file and applies its result, so that the next action uses
    /// the current state of the file.
    ///
    /// @param limit how long to wait for a file that does not answer; its check goes on afterwards
    /// @return whether the state of the file is known, `false` if the check still goes on
    public boolean finishCheck(final Duration limit) {
        final var start = System.nanoTime();
        while (this.check != null && awaitReading(limit.minusNanos(System.nanoTime() - start))) {
            evaluate(this.check);
        }
        return this.check == null;
    }

    /// {@return whether the running check has read the file within the time limit}
    private boolean awaitReading(final Duration limit) {
        try {
            this.check.reading().get(Math.max(0, limit.toNanos()), TimeUnit.NANOSECONDS);
            return true;
        } catch (ExecutionException _) {
            return true;
        } catch (TimeoutException _) {
            return false;
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void evaluate(final Check finished) {
        // An action that waited for the check has evaluated it already
        if (finished != this.check) {
            return;
        }
        this.check = null;
        if (finished.version() != this.fileVersion) {
            // Loading the outdated content would undo what was saved meanwhile
            this.checkAgain = true;
        } else if (finished.reading().state() == Future.State.SUCCESS) {
            update(finished.reading().resultNow());
        }
        if (this.checkAgain) {
            this.checkAgain = false;
            checkFile(finished.reader(), finished.uiExecutor());
        }
    }

    private void update(final FileState state) {
        if (state.canonical() != null) {
            this.canonicalFile = state.canonical();
        }
        if (state.missing()) {
            this.changedOnDisk.set(false);
            this.missing = true;
            updateDirty();
            return;
        }
        // A file that is only out of reach, such as on a disconnected drive, is still missing
        if (this.missing && state.regularFile()) {
            this.missing = false;
            updateDirty();
        }
        // The user decides about a file that is not readable any more
        if (detectChange(state) && !isDirty() && state.content() != null) {
            showContent(state.content());
        }
    }

    /// Looks whether saving to the given file would overwrite changes that another program
    /// made to the file of this editor.
    ///
    /// @param fileToSave the file to save to
    /// @return whether there are such changes
    public boolean overwritesForeignChanges(final Path fileToSave) {
        return isOwnFile(fileToSave) && detectChange(FileState.read(getFile()));
    }

    /// {@return whether saving to the given file would replace the different line ends in
    /// the file of this editor by a single kind}
    ///
    /// @param fileToSave the file to save to
    public boolean unifiesLineEnds(final Path fileToSave) {
        return isOwnFile(fileToSave) && this.knownContent != null
                && SourceFile.hasMixedLineEnds(this.knownContent) && !SourceFile.hasMixedLineEnds(getSource());
    }

    private boolean isOwnFile(final Path other) {
        return getFile() != null && SourceFile.canonicalPath(getFile()).equals(SourceFile.canonicalPath(other));
    }

    private boolean detectChange(final FileState state) {
        // What is not a file any more has no content that could get lost
        this.changedOnDisk.set(state.regularFile() && !isKnown(state));
        return isChangedOnDisk();
    }

    private boolean isKnown(final FileState state) {
        if (this.knownContent != null) {
            return this.knownContent.equals(state.content());
        }
        return this.keptBytes != null && Arrays.equals(this.keptBytes, state.bytes());
    }

    /// Discards the source of this editor and loads the file again.
    ///
    /// @throws IOException if an I/O error occurs; the editor keeps its source then
    void reloadFile() throws IOException {
        loadFile(getFile());
    }

    /// Keeps the source of this editor although the file was changed. Saving overwrites
    /// the file with it.
    void keepSource() {
        final var state = FileState.read(getFile());
        this.knownContent = state.content();
        this.keptBytes = state.bytes();
        this.changedOnDisk.set(false);
        this.fileVersion++;
        updateDirty();
    }

    /// Saves the current source code to the specified file. After saving, the dirty
    /// flag is cleared and the file path is updated.
    ///
    /// @param fileToSave the file to save to
    /// @throws IOException if an I/O error occurs
    public void saveFile(final Path fileToSave) throws IOException {
        requireNonNull(fileToSave);

        final var content = getSource();
        // The result is outdated after saving and therefore not applied
        if (this.check != null && isOwnFile(fileToSave)) {
            awaitReading(READING_LIMIT);
        }
        SourceFile.write(fileToSave, content);
        this.missing = false;
        this.dirty.set(false);
        this.canonicalFile = SourceFile.canonicalPath(fileToSave);
        this.file.set(fileToSave);
        this.knownContent = content;
        this.changedOnDisk.set(false);
        this.fileVersion++;
    }

    /// Follows the file of this editor to its new path after it was renamed. The source and its
    /// unsaved changes stay the same.
    ///
    /// @param newFile the new path of the file
    public void followFile(final Path newFile) {
        requireNonNull(newFile);

        this.canonicalFile = SourceFile.canonicalPath(newFile);
        this.file.set(newFile);
        this.fileVersion++;
    }

    /// Compiles the current source code. Included files are read again, as
    /// they may have been changed outside of the editor. If compilation produces diagnostics,
    /// they are added to the view model's diagnostics list. If the diagnostics
    /// contain errors, the compiled program is set to `null`. If compilation is
    /// successful, the compiled program is stored in the view model.
    ///
    /// Refuses to compile when the current diagnostics list already contains
    /// errors from earlier pipeline stages (linking, lexing, parsing) — the
    /// parser skips bad lines and produces a partial program from whatever was
    /// salvageable, so compiling that subset would yield a misleadingly
    /// successful build. This matters especially for include errors: a problem
    /// in an included file otherwise lets the master appear to compile.
    ///
    /// @return `true` if compilation succeeded without errors, `false` otherwise
    public boolean compile() {
        relink();

        final var parsed = getParsedProgram();
        if (parsed == null) {
            return false;
        }

        if (hasPreCompileErrors()) {
            return false;
        }

        final var compiler = new Compiler();
        final var compiled = compiler.compile(parsed);

        this.modifiableDiagnostics.addAll(compiled.diagnostics());
        this.compilerFinished = true;

        if (compiled.hasErrors()) {
            return false;
        }

        this.compiledProgram.set(compiled);
        return true;
    }

    /// Adds the problems that only the compiler finds, such as missing labels, to the diagnostics
    /// without compiling the program. Like compiling, this needs a program without other errors.
    public void checkProgram() {
        if (this.compilerFinished || getParsedProgram() == null || hasPreCompileErrors()) {
            return;
        }
        this.checkDiagnostics = new Compiler().check(getParsedProgram());
        this.modifiableDiagnostics.addAll(this.checkDiagnostics);
        this.compilerFinished = true;
    }

    /// Removes the problems that [#checkProgram] has found, but not those of a compilation.
    public void discardCheck() {
        if (!this.checkDiagnostics.isEmpty()) {
            this.modifiableDiagnostics.removeAll(this.checkDiagnostics);
            this.checkDiagnostics = List.of();
            this.compilerFinished = false;
        }
    }

    /// {@return whether the diagnostics list currently contains any
    /// error-severity entry from a pre-compile stage (linking, lexing, or
    /// parsing).}
    private boolean hasPreCompileErrors() {
        return this.modifiableDiagnostics.stream()
                .anyMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
    }

    /// Compares the source with the content of the file after one of them changed. Undoing all
    /// changes since the last saving leaves nothing to save.
    void updateDirty() {
        this.dirty.set(this.missing || !getSource().equals(this.knownContent));
    }
}
