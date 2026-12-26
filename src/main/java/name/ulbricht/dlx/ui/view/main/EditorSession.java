package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import name.ulbricht.dlx.config.Session;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;

/// Opens the files again that were open when the application was closed. A drive without a connection
/// must not delay the start, so its files are opened later, when they answer.
final class EditorSession {

    /// How long the files that answer wait for one that comes before them.
    private static final long LIMIT_NANOS = TimeUnit.SECONDS.toNanos(2);

    private final EditorTabs editorTabs;
    private final Executor reader;
    private final Executor uiExecutor;
    // Files that have not answered yet; closing the application now must not lose them
    private final Set<Path> waiting = new LinkedHashSet<>();
    // The main program of the restored session, or `null`
    private Path mainFile;

    /// Creates the session of the editor tabs.
    ///
    /// @param editorTabs the tabs with the source editors
    /// @param reader     runs every access to a file, which can take a long time, in the background
    /// @param uiExecutor runs the changes of the tabs
    EditorSession(final EditorTabs editorTabs, final Executor reader, final Executor uiExecutor) {
        this.editorTabs = requireNonNull(editorTabs);
        this.reader = requireNonNull(reader);
        this.uiExecutor = requireNonNull(uiExecutor);
    }

    /// {@return the files that are open now}
    Session getSession() {
        // The user may have opened a waiting file meanwhile
        final var files = new LinkedHashSet<>(this.editorTabs.getEditors().stream()
                .map(EditorView::getViewModel).map(EditorViewModel::getFile).filter(Objects::nonNull).toList());
        files.addAll(this.waiting);
        final var main = this.editorTabs.getMainEditor();
        return new Session(List.copyOf(files), this.editorTabs.getActiveEditor()
                .map(EditorView::getViewModel).map(EditorViewModel::getFile).orElse(null),
                main.isEmpty() && this.waiting.contains(this.mainFile) ? this.mainFile
                        : main.map(EditorView::getViewModel).map(EditorViewModel::getFile).orElse(null));
    }

    /// Opens the files of a session. Those that do not exist, are out of reach or cannot be read do
    /// not belong to the session any more.
    ///
    /// @param session    the files to open
    /// @param onRestored called on the UI thread as soon as the files are open, except those that do
    ///                   not answer
    void restore(final Session session, final Runnable onRestored) {
        if (session.files().isEmpty()) {
            onRestored.run();
            return;
        }
        this.waiting.addAll(session.files());
        this.mainFile = session.mainFile();
        final var checks = new LinkedHashMap<Path, FutureTask<Boolean>>();
        for (final var file : this.waiting) {
            final var check = new FutureTask<>(() -> Boolean.valueOf(Files.isRegularFile(file)));
            checks.put(file, check);
            this.reader.execute(check);
        }
        this.reader.execute(() -> openInOrder(checks, session.activeFile(), onRestored));
    }

    private void openInOrder(final Map<Path, FutureTask<Boolean>> checks, final Path activeFile,
            final Runnable onRestored) {
        final var start = System.nanoTime();
        final var late = new ArrayList<Path>();
        try {
            for (final var entry : checks.entrySet()) {
                final var file = entry.getKey();
                try {
                    final var rest = Math.max(0, LIMIT_NANOS - (System.nanoTime() - start));
                    open(file, entry.getValue().get(rest, TimeUnit.NANOSECONDS), file.equals(activeFile));
                } catch (TimeoutException _) {
                    late.add(file);
                }
            }
            this.uiExecutor.execute(onRestored);
            for (final var file : late) {
                // The user may already work with another file
                open(file, checks.get(file).get(), false);
            }
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        } catch (final ExecutionException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void open(final Path file, final Boolean exists, final boolean select) {
        this.uiExecutor.execute(() -> {
            this.waiting.remove(file);
            if (exists.booleanValue()) {
                this.editorTabs.restore(file, select);
                // The user may already have chosen another main program
                if (file.equals(this.mainFile) && this.editorTabs.getMainEditor().isEmpty()) {
                    this.editorTabs.findEditor(file).ifPresent(this.editorTabs::setMainEditor);
                }
            }
        });
    }
}
