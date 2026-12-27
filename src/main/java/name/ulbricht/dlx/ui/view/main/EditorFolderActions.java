package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.io.SourceFolder;
import name.ulbricht.dlx.io.Trash;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;
import name.ulbricht.dlx.ui.view.folder.FolderActions;

/// Changes files and folders on the disk. The open editors follow them, and programs that include
/// them are linked again.
final class EditorFolderActions implements FolderActions {

    private final EditorTabs editorTabs;
    private final UserPreferences userPreferences;

    /// Creates the actions.
    ///
    /// @param editorTabs      the tabs with the source editors
    /// @param userPreferences the preferences with the recent files
    EditorFolderActions(final EditorTabs editorTabs, final UserPreferences userPreferences) {
        this.editorTabs = requireNonNull(editorTabs);
        this.userPreferences = requireNonNull(userPreferences);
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
        this.editorTabs.getViewModels().forEach(editor -> findBelow(editor, source)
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
        this.editorTabs.checkFiles();
    }

    /// Another editor may still have the source of a deleted file with this path.
    private void requireNotOpen(final Path path, final Set<EditorViewModel> except) throws IOException {
        if (this.editorTabs.getViewModels().stream()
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
    ///
    /// @param places canonical paths of files or folders
    void refreshDependents(final List<Path> places) {
        this.editorTabs.getViewModels().stream()
                .filter(editor -> editor.dependsOn(file -> places.stream().anyMatch(file::startsWith)))
                .forEach(EditorViewModel::refresh);
    }
}
