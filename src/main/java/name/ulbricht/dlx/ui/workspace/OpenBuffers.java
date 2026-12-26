package name.ulbricht.dlx.ui.workspace;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import javafx.util.Subscription;
import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;

/// Workspace-wide registry of open editor view models, exposed as a
/// [BufferProvider] so the linker can prefer live editor content over the
/// on-disk version when resolving an `.include` directive.
///
/// When the source or the file of a tracked editor changes, every other editor that includes
/// its file is asked to [EditorViewModel#refresh] so masters whose included
/// files are open and edited stay in sync without an explicit save.
public final class OpenBuffers implements BufferProvider {

    // LinkedHashMap so iteration order matches attach order — primarily a
    // determinism choice; OpenBuffers' behaviour does not depend on order.
    private final Map<EditorViewModel, Subscription> editors = new LinkedHashMap<>();
    private Path baseFolder;

    /// Creates a new, empty registry.
    public OpenBuffers() {
    }

    /// Registers an editor so its live source becomes visible to the linker
    /// and edits in it trigger re-links of other editors.
    ///
    /// @param editor the editor to register
    public void add(final EditorViewModel editor) {
        requireNonNull(editor, "editor must not be null");
        if (this.editors.containsKey(editor)) {
            return;
        }
        // Runnable subscribe form fires only on invalidation, not initially —
        // adding an editor must not synchronously trigger refresh on the rest.
        final var sourceSubscription = editor.sourceProperty().subscribe(() -> broadcast(editor, editor::hasFile));
        // Saved under another name: the buffer now belongs to the new file, no longer to the old one
        final var fileSubscription = editor.fileProperty().subscribe((oldFile, _) -> {
            broadcast(editor, oldFile == null ? _ -> false : SourceFile.canonicalPath(oldFile)::equals);
            broadcast(editor, editor::hasFile);
        });
        this.editors.put(editor, sourceSubscription.and(fileSubscription));
    }

    /// Unregisters an editor. After removal, every remaining editor that includes
    /// its file is asked to refresh — masters that depended on this editor's live
    /// buffer must now fall back to the on-disk content (or to a different open buffer for the
    /// same file, if there is one).
    ///
    /// @param editor the editor to remove
    public void remove(final EditorViewModel editor) {
        requireNonNull(editor, "editor must not be null");
        final var sub = this.editors.remove(editor);
        if (sub == null) {
            return;
        }
        sub.unsubscribe();
        broadcast(editor, editor::hasFile);
    }

    @Override
    public Optional<String> sourceFor(final Path canonical) {
        requireNonNull(canonical, "canonical must not be null");
        for (final var editor : this.editors.keySet()) {
            if (editor.hasFile(canonical)) {
                return Optional.ofNullable(editor.getSource());
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<Path> baseFolder() {
        return Optional.ofNullable(this.baseFolder);
    }

    /// Sets the folder in which programs that have never been saved look for the files they
    /// include, and re-links these programs.
    ///
    /// @param folder the folder, or `null` for none
    public void setBaseFolder(final Path folder) {
        this.baseFolder = folder;
        this.editors.keySet().stream().filter(editor -> editor.getFile() == null).forEach(EditorViewModel::refresh);
    }

    /// Re-links every other editor that depends on a file of the originator. The
    /// remaining ones keep their state, such as the problems of the last
    /// compilation.
    private void broadcast(final EditorViewModel originator, final Predicate<Path> isFile) {
        for (final var editor : this.editors.keySet()) {
            if (editor != originator && editor.dependsOn(isFile)) {
                editor.refresh();
            }
        }
    }
}
