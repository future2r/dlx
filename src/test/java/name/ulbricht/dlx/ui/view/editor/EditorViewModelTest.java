package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.asm.Diagnostic;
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
    private volatile long pauseEnd = Long.MAX_VALUE;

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

        this.editor.checkFile(Runnable::run, Runnable::run);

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

        this.editor.checkFile(Runnable::run, Runnable::run);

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

        this.editor.checkFile(Runnable::run, Runnable::run);

        assertState(LOADED, true, false);
        assertFalse(this.editor.overwritesForeignChanges(this.file));
        this.editor.saveFile(this.file);
        assertEquals(LOADED, Files.readString(this.file));
    }

    @Test
    @DisplayName("a file that cannot be read any more does not replace the source")
    void unreadable() throws IOException {
        Files.write(this.file, new byte[] { (byte) 0xFC });

        this.editor.checkFile(Runnable::run, Runnable::run);

        assertState(LOADED, false, true);
        assertThrows(IOException.class, this.editor::reloadFile);
        this.editor.keepSource();
        assertState(LOADED, true, false);

        this.editor.checkFile(Runnable::run, Runnable::run);
        assertState(LOADED, true, false);
        assertFalse(this.editor.overwritesForeignChanges(this.file));

        Files.write(this.file, new byte[] { (byte) 0xFD });
        this.editor.checkFile(Runnable::run, Runnable::run);
        assertState(LOADED, true, true);
    }

    @Test
    @DisplayName("a file that exists again no longer counts as modified and is loaded if it changed")
    void restored() throws IOException {
        for (final var content : new String[] { LOADED, FOREIGN }) {
            Files.delete(this.file);
            this.editor.checkFile(Runnable::run, Runnable::run);
            this.editor.checkFile(Runnable::run, Runnable::run);
            assertTrue(this.editor.isDirty());

            Files.writeString(this.file, content);
            this.editor.checkFile(Runnable::run, Runnable::run);

            assertState(content, false, false);
        }
    }

    @Test
    @DisplayName("the source of a missing file stays modified while something else has its name")
    void replacedByDirectory() throws IOException {
        Files.delete(this.file);
        this.editor.checkFile(Runnable::run, Runnable::run);
        Files.createDirectory(this.file);

        this.editor.checkFile(Runnable::run, Runnable::run);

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
        this.editor.checkFile(Runnable::run, Runnable::run);
        Files.move(away, folder);

        assertEquals(canonical, this.editor.canonicalPath());
    }


    @Test
    @DisplayName("edits stay modified when a missing file exists again")
    void restoredAfterEdit() throws IOException {
        Files.delete(this.file);
        this.editor.checkFile(Runnable::run, Runnable::run);
        edit();
        Files.writeString(this.file, LOADED);

        this.editor.checkFile(Runnable::run, Runnable::run);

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
        this.editor.checkFile(Runnable::run, Runnable::run);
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
    @DisplayName("a file that does not answer blocks nothing and is checked once more afterwards")
    void slowFile() throws IOException {
        final var waiting = new ArrayList<Runnable>();
        Files.writeString(this.file, FOREIGN);
        for (var i = 0; i < 3; i++) {
            this.editor.checkFile(waiting::add, Runnable::run);
        }
        assertEquals(1, waiting.size());
        assertState(LOADED, false, false);

        waiting.getFirst().run();
        assertState(FOREIGN, false, false);
        assertEquals(2, waiting.size());
        waiting.getLast().run();
        assertEquals(2, waiting.size());
    }

    @Test
    @DisplayName("text that was entered or saved during the check is not replaced")
    void changedDuringCheck() throws IOException {
        final var results = new ArrayList<Runnable>();
        Files.writeString(this.file, FOREIGN);
        this.editor.checkFile(Runnable::run, results::add);
        this.editor.setSource(EDITED);
        this.editor.updateDirty();
        results.removeFirst().run();
        assertState(EDITED, true, true);

        this.editor.checkFile(Runnable::run, results::add);
        this.editor.saveFile(this.file);
        results.removeFirst().run();
        assertState(EDITED, false, false);

        // The outdated result is replaced by a new one
        results.removeFirst().run();
        assertState(EDITED, false, false);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("an action can wait for the result of a running check, but not longer than the limit")
    void finishCheck() throws IOException {
        final var waiting = new ArrayList<Runnable>();
        Files.writeString(this.file, FOREIGN);
        this.editor.checkFile(waiting::add, Runnable::run);
        assertFalse(this.editor.finishCheck(Duration.ofMillis(1)));
        assertState(LOADED, false, false);

        final var results = new ArrayList<Runnable>();
        waiting.removeFirst().run();
        assertState(FOREIGN, false, false);

        Files.writeString(this.file, LOADED);
        this.editor.checkFile(Runnable::run, results::add);
        assertTrue(this.editor.finishCheck(Duration.ofSeconds(10)));
        assertState(LOADED, false, false);

        // The result was already applied
        Files.writeString(this.file, FOREIGN);
        this.editor.setSource(EDITED);
        this.editor.updateDirty();
        results.removeFirst().run();
        assertState(EDITED, true, false);
        assertTrue(results.isEmpty());
    }

    @Test
    @DisplayName("saving waits until a running check has read the file")
    void saveDuringCheck() throws Exception {
        final var threads = new ArrayList<Thread>();
        edit();
        this.editor.checkFile(task -> threads.add(Thread.ofPlatform().start(() -> {
            pause();
            task.run();
        })), _ -> { });

        this.editor.saveFile(this.file);

        // The check read the file before it was written
        assertEquals(EDITED, Files.readString(this.file));
        assertTrue(System.nanoTime() - this.pauseEnd >= 0);
        threads.getFirst().join();
    }

    private void pause() {
        try {
            Thread.sleep(300);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
        this.pauseEnd = System.nanoTime();
    }

    @Test
    @DisplayName("a check finds the problems of the compiler once and compiles nothing")
    void checkProgram() {
        this.editor.setSource(".text\nj nowhere\n");
        assertEquals(List.of(), messages());

        this.editor.checkProgram();
        this.editor.checkProgram();
        assertEquals(List.of("Undefined label 'nowhere'"), messages());

        this.editor.setSource(".text\ntrap 0\n");
        this.editor.checkProgram();
        assertEquals(List.of(), messages());
        assertNull(this.editor.getCompiledProgram());
    }

    @Test
    @DisplayName("a check adds nothing to a program with other errors, which can hide a label")
    void checkIncompleteProgram() {
        this.editor.setSource(".text\nend: add r1\nj end\n");
        final var before = messages();
        assertEquals(1, before.size());

        this.editor.checkProgram();

        assertEquals(before, messages());
    }

    @Test
    @DisplayName("a check and its removal keep what compiling has found")
    void checkAfterCompile() {
        this.editor.setSource(".data\n.byte 300\n");
        assertTrue(this.editor.compile());
        final var compiled = messages();
        assertEquals(1, compiled.size());

        this.editor.checkProgram();
        this.editor.discardCheck();

        assertEquals(compiled, messages());
        assertNotNull(this.editor.getCompiledProgram());
    }

    @Test
    @DisplayName("the problems of a check can be removed and found again")
    void discardCheck() {
        this.editor.setSource(".text\nj nowhere\n");
        this.editor.checkProgram();

        this.editor.discardCheck();
        assertEquals(List.of(), messages());

        this.editor.checkProgram();
        assertEquals(1, messages().size());
    }

    private List<String> messages() {
        return this.editor.getDiagnostics().stream().map(Diagnostic::message).toList();
    }

    @Test
    @DisplayName("a new program has no file to check")
    void newFile() throws IOException {
        final var untitled = new EditorViewModel();
        untitled.newFile();

        untitled.checkFile(Runnable::run, Runnable::run);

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
        this.editor.checkFile(Runnable::run, Runnable::run);
    }

    private void assertState(final String source, final boolean dirty, final boolean changedOnDisk) {
        assertEquals(source, this.editor.getSource());
        assertEquals(Boolean.valueOf(dirty), Boolean.valueOf(this.editor.isDirty()));
        assertEquals(Boolean.valueOf(changedOnDisk), Boolean.valueOf(this.editor.isChangedOnDisk()));
    }
}
