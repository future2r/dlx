package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.io.FolderLinks;

@DisplayName("Editor view model: files changed by other programs")
final class EditorViewModelTest {

    private static final String LOADED = "trap 0\n";
    private static final String EDITED = "trap 1\n";
    private static final String FOREIGN = "trap 2\n";

    @TempDir
    private Path dir;
    private Path file;
    private EditorViewModel editor;

    @BeforeEach
    void setUp() throws IOException {
        this.file = Files.writeString(this.dir.resolve("main.s"), LOADED);
        this.editor = new EditorViewModel();
        this.editor.loadFile(this.file);
    }

    @Test
    @DisplayName("a changed file is loaded again if there are no unsaved changes")
    void reloaded() throws IOException {
        Files.writeString(this.file, FOREIGN);

        this.editor.checkFile();

        assertState(FOREIGN, false, false);
    }

    @Test
    @DisplayName("unsaved changes are kept until the user decides to load the file again")
    void conflictReload() throws IOException {
        conflict();
        assertState(EDITED, true, true);

        this.editor.reloadFile();

        assertState(FOREIGN, false, false);
    }

    @Test
    @DisplayName("the user can keep the unsaved changes, a later change of the file is noticed again")
    void conflictKeep() throws IOException {
        conflict();

        this.editor.keepSource();

        assertState(EDITED, true, false);
        assertFalse(this.editor.overwritesForeignChanges(this.file));
        Files.writeString(this.file, "trap 3\n");
        assertTrue(this.editor.overwritesForeignChanges(this.file));
    }

    @Test
    @DisplayName("a file that was written with the same content has not changed")
    void sameContent() throws IOException {
        edit();
        Files.setLastModifiedTime(this.file, FileTime.fromMillis(0));

        this.editor.checkFile();

        assertState(EDITED, true, false);
    }

    @Test
    @DisplayName("a change is noticed before saving, but not one of the editor itself or of another file")
    void beforeSaving() throws IOException {
        edit();
        this.editor.saveFile(this.file);
        assertFalse(this.editor.overwritesForeignChanges(this.file));

        Files.writeString(this.file, FOREIGN);

        assertFalse(this.editor.overwritesForeignChanges(this.dir.resolve("other.s")));
        assertTrue(this.editor.overwritesForeignChanges(this.file));
        assertTrue(this.editor.isChangedOnDisk());
    }

    @Test
    @DisplayName("the source of a deleted file counts as modified and can be saved again")
    void deleted() throws IOException {
        Files.delete(this.file);

        this.editor.checkFile();

        assertState(LOADED, true, false);
        assertFalse(this.editor.overwritesForeignChanges(this.file));
        this.editor.saveFile(this.file);
        assertEquals(LOADED, Files.readString(this.file));
    }

    @Test
    @DisplayName("a file that cannot be read any more does not replace the source")
    void unreadable() throws IOException {
        Files.write(this.file, new byte[] { (byte) 0xFC });

        this.editor.checkFile();

        assertState(LOADED, false, true);
        assertThrows(IOException.class, this.editor::reloadFile);
        this.editor.keepSource();
        assertState(LOADED, true, false);

        this.editor.checkFile();
        assertState(LOADED, true, false);
        assertFalse(this.editor.overwritesForeignChanges(this.file));

        Files.write(this.file, new byte[] { (byte) 0xFD });
        this.editor.checkFile();
        assertState(LOADED, true, true);
    }

    @Test
    @DisplayName("a file that exists again no longer counts as modified and is loaded if it changed")
    void restored() throws IOException {
        for (final var content : new String[] { LOADED, FOREIGN }) {
            Files.delete(this.file);
            this.editor.checkFile();
            this.editor.checkFile();
            assertTrue(this.editor.isDirty());

            Files.writeString(this.file, content);
            this.editor.checkFile();

            assertState(content, false, false);
        }
    }

    @Test
    @DisplayName("the source of a missing file stays modified while something else has its name")
    void replacedByDirectory() throws IOException {
        Files.delete(this.file);
        this.editor.checkFile();
        Files.createDirectory(this.file);

        this.editor.checkFile();

        assertState(LOADED, true, false);
    }

    @Test
    @DisplayName("the resolved path is kept while the folder of the file is out of reach")
    void folderOutOfReach() throws Exception {
        final var folder = Files.createDirectory(this.dir.resolve("folder"));
        final var link = FolderLinks.create(this.dir.resolve("link"), folder);
        final var linked = Files.writeString(link.resolve("part.s"), LOADED);
        this.editor.loadFile(linked);
        final var canonical = this.editor.canonicalPath();
        assertEquals(folder.toRealPath().resolve("part.s"), canonical.orElseThrow());

        final var away = Files.move(folder, this.dir.resolve("away"));
        this.editor.checkFile();
        Files.move(away, folder);

        assertEquals(canonical, this.editor.canonicalPath());
    }


    @Test
    @DisplayName("edits stay modified when a missing file exists again")
    void restoredAfterEdit() throws IOException {
        Files.delete(this.file);
        this.editor.checkFile();
        edit();
        Files.writeString(this.file, LOADED);

        this.editor.checkFile();

        assertState(EDITED, true, false);
    }

    @Test
    @DisplayName("the source counts as modified only while it differs from the last saved one")
    void backToSaved() throws IOException {
        edit();
        assertState(EDITED, true, false);
        this.editor.setSource(LOADED);
        this.editor.updateDirty();
        assertState(LOADED, false, false);

        edit();
        this.editor.saveFile(this.file);
        this.editor.setSource(LOADED);
        this.editor.updateDirty();
        assertState(LOADED, true, false);
    }

    @Test
    @DisplayName("undoing the changes does not hide that the file is missing or has other content")
    void backToLoaded() throws IOException {
        Files.delete(this.file);
        this.editor.checkFile();
        edit();
        this.editor.setSource(LOADED);
        this.editor.updateDirty();
        assertState(LOADED, true, false);

        conflict();
        this.editor.keepSource();
        this.editor.setSource(LOADED);
        this.editor.updateDirty();
        assertState(LOADED, true, false);
    }

    @Test
    @DisplayName("a new program has no file to check")
    void newFile() throws IOException {
        final var untitled = new EditorViewModel();
        untitled.newFile();

        untitled.checkFile();

        assertFalse(untitled.isDirty());
        assertFalse(untitled.overwritesForeignChanges(this.file));
        assertFalse(untitled.unifiesLineEnds(this.file));
    }

    @Test
    @DisplayName("replacing different line ends is noticed once")
    void lineEnds() throws IOException {
        Files.writeString(this.file, "trap 1\ntrap 0\r\n");
        this.editor.loadFile(this.file);
        assertFalse(this.editor.unifiesLineEnds(this.file));

        this.editor.setSource("trap 1\r\ntrap 0\r\n");

        assertTrue(this.editor.unifiesLineEnds(this.file));
        assertFalse(this.editor.unifiesLineEnds(this.dir.resolve("other.s")));
        this.editor.saveFile(this.file);
        assertFalse(this.editor.unifiesLineEnds(this.file));
    }

    private void edit() {
        this.editor.setSource(EDITED);
        this.editor.updateDirty();
    }

    private void conflict() throws IOException {
        edit();
        Files.writeString(this.file, FOREIGN);
        this.editor.checkFile();
    }

    private void assertState(final String source, final boolean dirty, final boolean changedOnDisk) {
        assertEquals(source, this.editor.getSource());
        assertEquals(Boolean.valueOf(dirty), Boolean.valueOf(this.editor.isDirty()));
        assertEquals(Boolean.valueOf(changedOnDisk), Boolean.valueOf(this.editor.isChangedOnDisk()));
    }
}
