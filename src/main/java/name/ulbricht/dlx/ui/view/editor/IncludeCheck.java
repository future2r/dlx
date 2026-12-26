package name.ulbricht.dlx.ui.view.editor;

import static java.util.Objects.requireNonNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/// Looks whether another program changed, deleted or created files that a program includes. Files
/// that are open in an editor are left out, because the program uses the source of the editor.
final class IncludeCheck {

    private final Predicate<Path> open;
    private final Runnable changed;
    // The included files with the source the program uses, or empty for a file without a readable one
    private Map<Path, Optional<String>> files = Map.of();
    // Counts how often the program was linked: what was read before is outdated
    private int version;
    // Whether a check is running, and whether to check once more afterwards
    private boolean running;
    private boolean again;

    /// Creates a new check without files.
    ///
    /// @param open    tells whether the file with a canonical path is open in an editor
    /// @param changed called after a check that found a change
    IncludeCheck(final Predicate<Path> open, final Runnable changed) {
        this.open = requireNonNull(open);
        this.changed = requireNonNull(changed);
    }

    /// Changes the files to look for, after the program was linked with their current sources.
    ///
    /// @param newFiles the canonical paths of the files with the source the program uses
    void setFiles(final Map<Path, Optional<String>> newFiles) {
        this.files = Map.copyOf(newFiles);
        this.version++;
    }

    /// Reads the files and compares them with the sources the program uses.
    ///
    /// @param reader     runs the reading of the files, which can take a long time
    /// @param uiExecutor runs the evaluation of the result
    void start(final Executor reader, final Executor uiExecutor) {
        // Files that do not answer must not collect more and more waiting threads
        if (this.running) {
            this.again = true;
            return;
        }
        final var paths = this.files.keySet().stream().filter(this.open.negate()).toList();
        if (paths.isEmpty()) {
            return;
        }

        this.running = true;
        final var startVersion = this.version;
        final var reading = new FutureTask<>(() -> read(paths));
        reader.execute(() -> {
            reading.run();
            uiExecutor.execute(() -> {
                this.running = false;
                evaluate(reading, startVersion);
                if (this.again) {
                    this.again = false;
                    start(reader, uiExecutor);
                }
            });
        });
    }

    /// {@return what was found for the files, without those on a drive that does not exist any more}
    private static Map<Path, FileState> read(final List<Path> paths) {
        final var states = paths.stream().collect(Collectors.toMap(path -> path, FileState::read));
        // Such as a disconnected network drive, whose files look like deleted ones
        states.keySet().removeIf(path -> Files.notExists(path.getRoot()));
        return states;
    }

    private void evaluate(final FutureTask<Map<Path, FileState>> reading, final int startVersion) {
        // Linking the program meanwhile has read the files as well
        if (startVersion == this.version && reading.state() == Future.State.SUCCESS
                && reading.resultNow().entrySet().stream()
                        .anyMatch(entry -> isChanged(entry.getKey(), entry.getValue()))) {
            this.changed.run();
        }
    }

    private boolean isChanged(final Path path, final FileState state) {
        if (this.open.test(path)) {
            return false;
        }
        final var used = this.files.get(path);
        if (state.content() != null) {
            return !used.equals(Optional.of(state.content()));
        }
        // The program keeps the source of a file that is only out of reach, such as on a server
        return used.isPresent() && (state.missing() || state.regularFile());
    }
}
