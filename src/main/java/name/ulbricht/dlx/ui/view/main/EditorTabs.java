package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Subscription;
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.io.SourceFolder;
import name.ulbricht.dlx.io.Trash;
import name.ulbricht.dlx.ui.event.TextPositionEvent;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.control.Alerts;
import name.ulbricht.dlx.ui.util.FontUtil;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;
import name.ulbricht.dlx.ui.view.folder.FolderActions;
import name.ulbricht.dlx.ui.view.problems.SourceOrigin;
import name.ulbricht.dlx.ui.view.search.OpenSource;
import name.ulbricht.dlx.ui.view.search.SearchResult;
import name.ulbricht.dlx.ui.workspace.OpenBuffers;
import name.ulbricht.dlx.util.TextPosition;

/// The tabs with the source editors of the main view: opens, finds, saves and closes them and
/// collects the sources that can have problems.
final class EditorTabs implements FolderActions {

    private static final System.Logger LOG = System.getLogger(EditorTabs.class.getName());

    private static final String MAIN_PROGRAM_STYLE = "main-program";

    /// How long an action waits for files that are being checked. The window does not respond meanwhile.
    private static final Duration CHECK_LIMIT = Duration.ofSeconds(2);

    /// How long the user has to stop typing until the programs are checked.
    private static final javafx.util.Duration TYPING_PAUSE = javafx.util.Duration.millis(500);

    private final TabPane tabPane;
    private final FileChooser openFileChooser;
    private final FileChooser saveFileChooser;
    private final UserPreferences userPreferences;
    private final Supplier<Window> window;
    private final Runnable onSaved;
    private Font font;

    private final ReadOnlyObjectWrapper<EditorView> activeEditor = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<EditorView> mainEditor = new ReadOnlyObjectWrapper<>();
    private final ObservableList<SourceOrigin> sourceOrigins = FXCollections.observableArrayList();
    private final ObservableList<SourceOrigin> unmodifiableSourceOrigins = FXCollections
            .unmodifiableObservableList(this.sourceOrigins);
    private final OpenBuffers openBuffers = new OpenBuffers();
    // LinkedHashMap so rebuildSourceOrigins iterates editors in attach order;
    // this keeps the Problems-view group order stable across rebuilds.
    private final Map<EditorViewModel, Subscription> includedOriginsSubscriptions = new LinkedHashMap<>();
    private final PauseTransition typingPause = new PauseTransition(TYPING_PAUSE);

    /// Creates the management of the editor tabs.
    ///
    /// @param tabPane         the empty tab pane for the editors
    /// @param openFileChooser the dialog for opening a file
    /// @param saveFileChooser the dialog for saving a file
    /// @param userPreferences the preferences with the recent files and folder
    /// @param window          supplies the owner of the dialogs, which exists only after the view is shown
    /// @param onSaved         called after an editor was saved to a file or a missing file was created
    EditorTabs(final TabPane tabPane, final FileChooser openFileChooser, final FileChooser saveFileChooser,
            final UserPreferences userPreferences, final Supplier<Window> window, final Runnable onSaved) {
        this.tabPane = requireNonNull(tabPane);
        this.openFileChooser = requireNonNull(openFileChooser);
        this.saveFileChooser = requireNonNull(saveFileChooser);
        this.userPreferences = requireNonNull(userPreferences);
        this.window = requireNonNull(window);
        this.onSaved = requireNonNull(onSaved);

        this.font = FontUtil.toFont(userPreferences.getEditorFont());

        configureFileChoosers();
        this.typingPause.setOnFinished(_ -> checkPrograms());

        this.activeEditor.bind(this.tabPane.getSelectionModel().selectedItemProperty()
                .map(tab -> getEditor(tab).orElse(null)));
        this.tabPane.getTabs().addListener((ListChangeListener<Tab>) this::tabsChanged);
    }

    private void configureFileChoosers() {

        // Set the extension filters for the file choosers
        final var extensionFilters = List.of(
                createExtensionFilter("main.fileChooser.extension.asm", SourceFile.FILE_EXTENSIONS),
                createExtensionFilter("main.fileChooser.extension.all", List.of(".*")));
        this.openFileChooser.getExtensionFilters().addAll(extensionFilters);
        this.saveFileChooser.getExtensionFilters().addAll(extensionFilters);
    }

    /// {@return a read-only property with the editor of the selected tab, or `null` without a tab}
    ReadOnlyObjectProperty<EditorView> activeEditorProperty() {
        return this.activeEditor.getReadOnlyProperty();
    }

    /// {@return the editor of the selected tab}
    Optional<EditorView> getActiveEditor() {
        return Optional.ofNullable(this.activeEditor.get());
    }

    /// {@return a read-only property with the editor of the main program, or `null` if the program of
    /// the selected tab is compiled}
    ReadOnlyObjectProperty<EditorView> mainEditorProperty() {
        return this.mainEditor.getReadOnlyProperty();
    }

    /// {@return the editor of the main program, if the user has chosen one}
    Optional<EditorView> getMainEditor() {
        return Optional.ofNullable(this.mainEditor.get());
    }

    /// Chooses the program that is compiled whatever tab is selected. Closing its tab ends this.
    ///
    /// @param editor the editor of the program, or `null` to compile the one of the selected tab
    void setMainEditor(final EditorView editor) {
        this.mainEditor.set(editor);
        for (final var tab : this.tabPane.getTabs()) {
            tab.getStyleClass().remove(MAIN_PROGRAM_STYLE);
            if (editor != null && tab.getUserData() == editor) {
                tab.getStyleClass().add(MAIN_PROGRAM_STYLE);
            }
        }
    }

    /// {@return the editor of the program to compile: the main program or else the one of the
    /// selected tab}
    Optional<EditorView> getProgramEditor() {
        return getMainEditor().or(this::getActiveEditor);
    }

    /// {@return the editor of a file, if it is open}
    ///
    /// @param file the file to look for
    Optional<EditorView> findEditor(final Path file) {
        return findTab(file).flatMap(EditorTabs::getEditor);
    }

    /// {@return the editors of all tabs}
    List<EditorView> getEditors() {
        return this.tabPane.getTabs().stream()
                .map(EditorTabs::getEditor)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .toList();
    }

    /// {@return the open editors and the files they include, which can all have problems}
    ObservableList<SourceOrigin> getSourceOrigins() {
        return this.unmodifiableSourceOrigins;
    }

    /// Looks whether other programs changed the files of the open editors or the files they include.
    /// The file of every editor and its included files are read by threads of their own, so that one
    /// on a drive without a connection blocks no other editor.
    void checkFiles() {
        final Executor reader = task -> Thread.ofPlatform().daemon().name("file-checker").start(task);
        getEditors().stream().map(EditorView::getViewModel).forEach(editor -> {
            editor.checkFile(reader, ViewServices.uiExecutor());
            editor.checkIncludes(reader, ViewServices.uiExecutor());
        });
    }

    /// Waits for the running checks of the files that the program to compile consists of, but
    /// together not longer than the limit.
    void finishProgramChecks() {
        final var start = System.nanoTime();
        final var finished = new HashSet<EditorViewModel>();
        var next = getProgramEditor().map(EditorView::getViewModel);
        while (next.isPresent()) {
            next.get().finishCheck(CHECK_LIMIT.minusNanos(System.nanoTime() - start));
            finished.add(next.get());
            // The changed text of a file can include further files
            next = findIncluded(finished);
        }
    }

    /// {@return an open editor of a file that the program to compile includes}
    ///
    /// @param except the editors to leave out
    private Optional<EditorViewModel> findIncluded(final Set<EditorViewModel> except) {
        return getProgramEditor().map(EditorView::getViewModel).flatMap(program -> getEditors().stream()
                .map(EditorView::getViewModel)
                .filter(editor -> !except.contains(editor) && program.dependsOn(editor::hasFile))
                .findFirst());
    }

    @Override
    public void createFile(final Path file) throws IOException {
        requireNotOpen(file, Set.of());
        Files.createFile(file);
        // The file may be one that an include was missing
        refreshDependents(List.of(SourceFolder.locationOf(file)));
    }

    @Override
    public void createFolder(final Path folder) throws IOException {
        Files.createDirectory(folder);
    }

    @Override
    public void rename(final Path source, final Path target) throws IOException {
        final var oldPlaces = placesOf(source);
        final var moved = new LinkedHashMap<EditorViewModel, Path>();
        getEditors().stream().map(EditorView::getViewModel).forEach(editor -> findBelow(editor, source)
                .ifPresent(relative -> moved.put(editor, target.resolve(relative))));
        requireNotOpen(target, moved.keySet());

        SourceFolder.rename(source, target);

        moved.forEach(EditorViewModel::followFile);
        // Every added file comes first, so the oldest one has to be added first
        List.copyOf(this.userPreferences.getRecentFiles()).reversed().stream()
                .filter(file -> file.startsWith(source)).forEach(file -> {
                    this.userPreferences.removeRecentFile(file);
                    this.userPreferences.addRecentFile(target.resolve(source.relativize(file)));
                });
        refreshDependents(oldPlaces);
    }

    @Override
    public boolean movesToTrash(final Path path) {
        return Trash.accepts(path);
    }

    @Override
    public void delete(final Path path) throws IOException {
        final var oldPlaces = placesOf(path);
        Trash.delete(path);
        this.userPreferences.removeRecentFile(path);
        refreshDependents(oldPlaces);
        // An open editor keeps the source, which now counts as modified
        checkFiles();
    }

    /// Another editor may still have the source of a deleted file with this path.
    private void requireNotOpen(final Path path, final Set<EditorViewModel> except) throws IOException {
        if (getEditors().stream().map(EditorView::getViewModel)
                .anyMatch(editor -> !except.contains(editor) && findBelow(editor, path).isPresent())) {
            throw new FileAlreadyExistsException(path.toString());
        }
    }

    /// {@return the path of the file of an editor relative to a folder that contains it, an empty
    /// path if it is the given file itself, or nothing if it is somewhere else}
    private static Optional<Path> findBelow(final EditorViewModel editor, final Path path) {
        if (editor.getFile() == null) {
            return Optional.empty();
        }
        final var absolute = path.toAbsolutePath().normalize();
        final var file = editor.getFile().toAbsolutePath().normalize();
        if (file.startsWith(absolute)) {
            return Optional.of(absolute.relativize(file));
        }
        final var location = SourceFolder.locationOf(path);
        return editor.canonicalPath().filter(canonical -> canonical.startsWith(location)).map(location::relativize);
    }

    /// {@return the canonical paths under which a program can include a file or the files of a folder}
    private static List<Path> placesOf(final Path path) {
        return List.of(SourceFolder.locationOf(path), SourceFile.canonicalPath(path));
    }

    /// Links the programs again that include something from one of the places.
    private void refreshDependents(final List<Path> places) {
        getEditors().stream().map(EditorView::getViewModel)
                .filter(editor -> editor.dependsOn(file -> places.stream().anyMatch(file::startsWith)))
                .forEach(EditorViewModel::refresh);
    }

    /// Asks for every modified editor whether to save it.
    ///
    /// @return `true` if all changes were saved or discarded, `false` if the user cancelled
    boolean confirmClose() {
        return getEditors().stream().allMatch(this::confirmSaveIfDirty);
    }

    /// Sets the folder in which programs that have never been saved look for the files they include.
    ///
    /// @param folder the folder, or `null` for none
    void setBaseFolder(final Path folder) {
        this.openBuffers.setBaseFolder(folder);
    }

    /// Changes the font of all editors.
    ///
    /// @param font the new font
    void setFont(final EditorFont font) {
        this.font = FontUtil.toFont(font);
        getEditors().forEach(editor -> editor.setFont(this.font));
    }

    /// Opens a tab with a new program.
    void openNew() {
        add(EditorView.load(this.openBuffers));
    }

    /// Asks for a file and opens it.
    void chooseAndOpen() {
        chooseOpenFile().ifPresent(this::open);
    }

    /// Opens a file. If it is already open, its tab is selected.
    ///
    /// @param file the file to open
    void open(final Path file) {
        findTab(file).ifPresentOrElse(tab -> {
            this.tabPane.getSelectionModel().select(tab);
            this.userPreferences.addRecentFile(file);
        }, () -> {
            try {
                add(EditorView.load(file, this.openBuffers));
                this.userPreferences.addRecentFile(file);
            } catch (final IOException ex) {
                if (Files.notExists(file)) {
                    this.userPreferences.removeRecentFile(file);
                }
                Alerts.error(this.window.get(), Messages.getString("main.open.error").formatted(ex.getMessage()))
                        .showAndWait();
            }
        });
    }

    /// Creates an empty file that a program includes, with the folders it needs, and opens it. If
    /// the file exists by now, it is only opened.
    ///
    /// @param file the canonical path of the file
    void createAndOpen(final Path file) {
        try {
            if (Files.exists(file)) {
                refreshDependents(List.of(file));
            } else {
                Files.createDirectories(file.getParent());
                createFile(file);
            }
        } catch (final IOException ex) {
            Alerts.error(this.window.get(), Messages.getString("problems.createFile.error").formatted(ex.getMessage()))
                    .showAndWait();
            return;
        }
        this.onSaved.run();
        open(file);
    }

    /// Opens a file that was open before the application was closed. The recent files stay as they
    /// are, and a file that cannot be read is left out without a message.
    ///
    /// @param file   the file to open
    /// @param select whether to select its tab
    void restore(final Path file, final boolean select) {
        try {
            final var tab = findTab(file);
            if (tab.isEmpty()) {
                add(EditorView.load(file, this.openBuffers), select);
            } else if (select) {
                this.tabPane.getSelectionModel().select(tab.get());
            }
        } catch (final IOException ex) {
            LOG.log(System.Logger.Level.WARNING, "Cannot open " + file + " again", ex);
        }
    }

    /// Closes the active editor and gives the focus to the one that becomes active. The user can
    /// cancel this if there are changes.
    void closeActive() {
        final var tab = this.tabPane.getSelectionModel().getSelectedItem();
        getEditor(tab).filter(this::confirmSaveIfDirty).ifPresent(editorView -> {
            this.tabPane.getTabs().remove(tab);
            editorView.dispose();
            // The editor of a tab that was just selected cannot get the focus yet
            Platform.runLater(() -> getActiveEditor().ifPresent(EditorView::requestFocus));
        });
    }

    private Optional<Tab> findTab(final Path file) {
        final var canonical = SourceFile.canonicalPath(file);
        return this.tabPane.getTabs().stream()
                .filter(tab -> getEditor(tab)
                        .filter(view -> view.getViewModel().hasFile(canonical))
                        .isPresent())
                .findFirst();
    }

    private void add(final EditorView editorView) {
        add(editorView, true);
    }

    private void add(final EditorView editorView, final boolean select) {
        editorView.setFont(this.font);
        final var tab = ViewTabs.create(editorView);

        tab.setOnCloseRequest(event -> {
            if (!confirmSaveIfDirty(editorView)) {
                event.consume();
            }
        });
        tab.setOnClosed(_ -> editorView.dispose());

        this.tabPane.getTabs().add(tab);
        if (select) {
            this.tabPane.getSelectionModel().select(tab);
        }
    }

    private static Optional<EditorView> getEditor(final Tab tab) {
        if (tab != null && tab.getUserData() instanceof final EditorView editorView) {
            return Optional.of(editorView);
        }
        return Optional.empty();
    }

    /// Shows the position of an event in the editor of its source, which is opened if necessary.
    ///
    /// @param event the event with the source and the position
    void showTextPosition(final TextPositionEvent event) {
        final var sourceId = event.getSourceId();
        final var existingTab = findTab(sourceId);
        if (existingTab.isPresent()) {
            this.tabPane.getSelectionModel().select(existingTab.get());
            getEditor(existingTab.get()).ifPresent(
                    editorView -> editorView.showEditPosition(event.getTextPosition()));
            return;
        }

        // No open tab carries this sourceId directly. If it corresponds to a
        // virtual origin (a file included from a master), open or focus that
        // file's tab and navigate to the same position.
        findVirtualOriginPath(sourceId).ifPresent(path -> {
            open(path);
            findTab(path).flatMap(EditorTabs::getEditor).ifPresent(
                    editorView -> editorView.showEditPosition(event.getTextPosition()));
        });
    }

    /// {@return the current texts of all editors}
    List<OpenSource> getOpenSources() {
        return getEditors().stream().map(EditorView::getViewModel)
                .map(editor -> new OpenSource(editor.id(), editor.getName(), editor.canonicalPath().orElse(null),
                        editor.getSource()))
                .toList();
    }

    /// Shows a match of a search in the editor of its source, which is opened if necessary.
    ///
    /// @param result the file or editor with the match
    /// @param match  the position of the match
    void showMatch(final SearchResult result, final TextPosition match) {
        var tab = result.editorId() == null ? Optional.<Tab>empty() : findTab(result.editorId());
        if (tab.isPresent()) {
            this.tabPane.getSelectionModel().select(tab.get());
        } else if (result.file() != null) {
            open(result.file());
            tab = findTab(result.file());
        }
        tab.flatMap(EditorTabs::getEditor).ifPresent(editor -> editor.showMatch(match));
    }

    private Optional<Path> findVirtualOriginPath(final UUID sourceId) {
        return this.sourceOrigins.stream()
                .filter(origin -> sourceId.equals(origin.id()))
                .findFirst()
                .flatMap(SourceOrigin::path);
    }

    private Optional<Tab> findTab(final UUID sourceId) {
        return this.tabPane.getTabs().stream()
                .filter(tab -> getEditor(tab)
                        .map(view -> Boolean.valueOf(sourceId.equals(view.getViewModel().id())))
                        .orElse(Boolean.FALSE).booleanValue())
                .findFirst();
    }

    private void tabsChanged(final ListChangeListener.Change<? extends Tab> change) {
        while (change.next()) {
            if (change.wasRemoved()) {
                for (final var tab : change.getRemoved()) {
                    getEditor(tab).ifPresent(view -> {
                        detachEditor(view.getViewModel());
                        if (view == this.mainEditor.get()) {
                            setMainEditor(null);
                        }
                    });
                }
            }
            if (change.wasAdded()) {
                for (final var tab : change.getAddedSubList()) {
                    getEditor(tab).ifPresent(view -> attachEditor(view.getViewModel()));
                }
            }
        }
    }

    /// Registers an editor as a source origin (itself plus any currently
    /// resolved included files) and subscribes to future include changes so
    /// newly resolved files appear in the problems view and removed ones
    /// disappear. Also registers the editor with [#openBuffers] so its live
    /// source is visible to other editors' include resolution.
    private void attachEditor(final EditorViewModel editor) {
        if (this.includedOriginsSubscriptions.containsKey(editor)) {
            return;
        }
        this.openBuffers.add(editor);
        // Rebuild whenever an editor's include list changes (relink) or its
        // file path changes (Save As): the problems are grouped by file.
        final var includedSubscription = editor.includedOriginsProperty().subscribe(this::rebuildSourceOrigins);
        final var fileSubscription = editor.fileProperty().subscribe(this::rebuildSourceOrigins);
        // Every edit links the program again. Reading the value is necessary to be notified again.
        final var programSubscription = editor.parsedProgramProperty().subscribe(() -> {
            editor.getParsedProgram();
            this.typingPause.playFromStart();
        });
        this.includedOriginsSubscriptions.put(editor,
                includedSubscription.and(fileSubscription).and(programSubscription));
        rebuildSourceOrigins();
        this.typingPause.playFromStart();
    }

    /// Reverses [#attachEditor].
    private void detachEditor(final EditorViewModel editor) {
        final var subscription = this.includedOriginsSubscriptions.remove(editor);
        if (subscription != null) {
            subscription.unsubscribe();
        }
        this.openBuffers.remove(editor);
        rebuildSourceOrigins();
        this.typingPause.playFromStart();
    }

    /// Looks for the problems that only the compiler finds. A file that another open program includes
    /// is checked as a part of that program, because it can use labels from there.
    private void checkPrograms() {
        final var editors = getEditors().stream().map(EditorView::getViewModel).toList();
        for (final var editor : editors) {
            if (editors.stream().anyMatch(other -> other != editor && other.includes(editor::hasFile))) {
                editor.discardCheck();
            } else {
                editor.checkProgram();
            }
        }
    }

    /// Rebuilds [#sourceOrigins] from every attached editor's current state: first
    /// the editors, then the files they include. Called on every editor attach/detach
    /// and whenever any editor's file or includedOrigins list invalidates. The problems
    /// view combines the origins of the same file.
    private void rebuildSourceOrigins() {
        final var editors = this.includedOriginsSubscriptions.keySet();
        final var snapshot = new ArrayList<SourceOrigin>(editors);
        editors.forEach(editor -> snapshot.addAll(editor.includedOriginsProperty().get()));
        this.sourceOrigins.setAll(snapshot);
    }

    /// Checks if the editor is dirty and, if so, asks the user whether to save. Also asks if it is
    /// unknown whether the file still exists, because the source of a deleted file exists only in
    /// its editor.
    /// Returns `true` if the caller may proceed (saved or discarded), `false` if the
    /// user cancelled.
    private boolean confirmSaveIfDirty(final EditorView editor) {
        final var checked = editor.getViewModel().finishCheck(CHECK_LIMIT);
        if (!editor.getViewModel().isDirty()) {
            return checked || confirmWarning("main.close.unchecked", "main.close.anyway", editor);
        }

        final var question = Messages.getString("main.save.confirm").formatted(editor.getName());
        final var answer = Alerts.question(this.window.get(), question, Messages.getString("main.save.confirm.text"),
                Messages.getString("main.save.confirm.save"), Messages.getString("main.save.confirm.discard"))
                .showAndWait().orElse(ButtonType.CANCEL);
        return switch (answer.getButtonData()) {
            case YES -> save(editor);
            case NO -> true;
            default -> false;
        };
    }

    /// Saves the editor. If the editor has no file yet, prompts for a file name.
    ///
    /// @return `true` if the file was saved, `false` if the user cancelled or an
    ///         error occurred
    boolean save(final EditorView editor) {
        final var file = editor.getViewModel().getFile();
        if (file == null) {
            return saveAs(editor);
        }
        return saveToFile(editor, file);
    }

    /// Prompts for a file name and saves the editor.
    ///
    /// @return `true` if the file was saved, `false` if the user cancelled or an
    ///         error occurred
    boolean saveAs(final EditorView editor) {
        return chooseSaveFile().map(file -> Boolean.valueOf(saveAs(editor, file))).orElse(Boolean.FALSE)
                .booleanValue();
    }

    /// Saves the editor to the given file unless another editor has this file open:
    /// saving that editor later would overwrite the file with its older text.
    ///
    /// @return `true` if the file was saved
    boolean saveAs(final EditorView editor, final Path file) {
        if (findTab(file).flatMap(EditorTabs::getEditor).filter(other -> other != editor).isPresent()) {
            Alerts.error(this.window.get(), Messages.getString("main.save.alreadyOpen").formatted(file)).showAndWait();
            return false;
        }
        if (!saveToFile(editor, file)) {
            return false;
        }
        this.userPreferences.addRecentFile(file);
        return true;
    }

    private boolean saveToFile(final EditorView editor, final Path file) {
        final var editorViewModel = editor.getViewModel();
        // First, because an edit unifies the line ends, which the user is asked about
        if (this.userPreferences.isFormatOnSave()) {
            editor.format();
        }
        if (editorViewModel.overwritesForeignChanges(file)
                        && !confirmWarning("main.save.changedOnDisk", "main.save.anyway", editor)
                || editorViewModel.unifiesLineEnds(file)
                        && !confirmWarning("main.save.mixedLineEnds", "main.save.anyway", editor)) {
            return false;
        }
        try {
            editorViewModel.saveFile(file);
            this.onSaved.run();
            return true;
        } catch (final IOException ex) {
            Alerts.error(this.window.get(), Messages.getString("main.save.error").formatted(ex.getMessage()))
                    .showAndWait();
            return false;
        }
    }

    /// Asks whether to save or close an editor although something may get lost.
    private boolean confirmWarning(final String key, final String proceedKey, final EditorView editor) {
        final var message = Messages.getString(key).formatted(editor.getName());
        return Alerts.warning(this.window.get(), message, Messages.getString(proceedKey)).showAndWait()
                .filter(button -> button.getButtonData() == ButtonData.OK_DONE).isPresent();
    }

    private Optional<Path> chooseOpenFile() {
        this.openFileChooser.setInitialDirectory(getInitialDirectory());
        final var selectedFile = Optional.ofNullable(this.openFileChooser.showOpenDialog(this.window.get()))
                .map(File::toPath);

        selectedFile.ifPresent(file -> this.userPreferences.putMostRecentlyUsedDirectory(file.getParent()));

        return selectedFile;
    }

    private Optional<Path> chooseSaveFile() {
        this.saveFileChooser.setInitialDirectory(getInitialDirectory());
        final var selectedFile = Optional.ofNullable(this.saveFileChooser.showSaveDialog(this.window.get()))
                .map(File::toPath);

        selectedFile.ifPresent(file -> this.userPreferences.putMostRecentlyUsedDirectory(file.getParent()));

        return selectedFile;
    }

    /// {@return the folder for the file dialogs}. It is looked up only for a dialog, because a drive
    /// without a connection would delay the start of the application.
    private File getInitialDirectory() {
        return this.userPreferences.getRecentDirectory().toFile();
    }

    private static FileChooser.ExtensionFilter createExtensionFilter(final String key, final List<String> extensions) {
        return new FileChooser.ExtensionFilter(Messages.getString(key),
                extensions.stream().map(ext -> "*" + ext).toList());
    }
}
