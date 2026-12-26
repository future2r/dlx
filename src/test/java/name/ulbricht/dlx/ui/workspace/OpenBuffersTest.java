package name.ulbricht.dlx.ui.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.io.FolderLinks;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;

@DisplayName("Open buffers")
final class OpenBuffersTest {

    @TempDir
    private Path dir;
    private OpenBuffers buffers;
    private EditorViewModel main;
    private EditorViewModel part;

    @BeforeEach
    void setUp() throws IOException {
        this.buffers = new OpenBuffers();
        this.part = editor("part.s", ".text\ntrap 1\n");
        this.main = editor("main.s", ".include \"part.s\"\n.text\ntrap 0\n");
    }

    @Test
    @DisplayName("an edit in an included file updates the program that includes it")
    void includedFileEdited() {
        assertEquals(2, this.main.getParsedProgram().code().size());

        this.part.sourceProperty().set(".text\ntrap 1\ntrap 2\n");

        assertEquals(3, this.main.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("closing an included file returns to the content on the disk")
    void includedFileClosed() {
        this.part.sourceProperty().set(".text\ntrap 1\ntrap 2\n");

        this.buffers.remove(this.part);

        assertEquals(2, this.main.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("an edit in an unrelated file keeps the compiled program")
    void unrelatedFileEdited() throws IOException {
        final var other = editor("other.s", "");
        this.main.compile();
        assertNotNull(this.main.getCompiledProgram());

        other.sourceProperty().set("trap 0");
        assertNotNull(this.main.getCompiledProgram());

        this.part.sourceProperty().set(".text\n");
        assertNull(this.main.getCompiledProgram());
    }

    @Test
    @DisplayName("an include that was missing is resolved after the file was created")
    void missingIncludeCreated() throws IOException {
        final var importer = editor("importer.s", ".include \"late.s\"\n");
        assertEquals(1, importer.getDiagnostics().size());

        final var late = new EditorViewModel();
        late.sourceProperty().set(".text\ntrap 0\n");
        this.buffers.add(late);
        late.saveFile(this.dir.resolve("late.s"));

        assertEquals(0, importer.getDiagnostics().size());
        assertEquals(1, importer.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("an included file is found under any spelling of its path")
    void includedFileOtherSpelling() throws IOException {
        this.buffers.remove(this.part);
        Files.createDirectory(this.dir.resolve("sub"));
        final var other = editor("sub/../part.s", ".text\n");

        other.sourceProperty().set(".text\ntrap 1\ntrap 2\n");

        assertEquals(3, this.main.getParsedProgram().code().size());
        assertEquals(this.part.canonicalPath(), other.canonicalPath());
    }

    @Test
    @DisplayName("an included file that was deleted is used as long as it is open")
    void includedFileDeleted() throws IOException {
        Files.delete(this.part.getFile());
        this.part.sourceProperty().set(".text\ntrap 1\ntrap 2\n");

        assertTrue(this.main.compile());
        assertEquals(12, this.main.getCompiledProgram().program().length);

        this.buffers.remove(this.part);
        assertEquals(1, this.main.getDiagnostics().size());
        assertFalse(this.main.compile());
    }

    @Test
    @DisplayName("an included file is used while its linked folder is out of reach")
    void includedFolderOutOfReach() throws Exception {
        final var folder = Files.createDirectory(this.dir.resolve("folder"));
        FolderLinks.create(this.dir.resolve("link"), folder);
        final var linkedPart = editor("link/part.s", ".text\ntrap 1\n");
        final var linkedMain = editor("link/main.s", ".include \"part.s\"\n.text\ntrap 0\n");

        Files.move(folder, this.dir.resolve("away"));
        linkedPart.checkFile(Runnable::run, Runnable::run);

        assertTrue(linkedMain.compile());
        linkedPart.sourceProperty().set(".text\ntrap 1\ntrap 2\n");
        assertEquals(3, linkedMain.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("deleted files that include each other are reported as a cycle")
    void deletedCycle() throws IOException {
        this.part.sourceProperty().set(".include \"main.s\"\n");
        Files.delete(this.part.getFile());
        Files.delete(this.main.getFile());

        assertFalse(this.main.compile());

        assertTrue(this.main.includedOriginsProperty().getFirst().diagnosticsProperty().getFirst().message()
                .startsWith("Cyclic include"));
    }

    @Test
    @DisplayName("compiling uses the current content of an included file that is not open")
    void includedFileChangedOnDisk() throws IOException {
        this.buffers.remove(this.part);
        Files.writeString(this.part.getFile(), ".text\ntrap 1\ntrap 2\n");

        assertTrue(this.main.compile());

        assertEquals(12, this.main.getCompiledProgram().program().length);
    }

    @Test
    @DisplayName("after Save As the included file is read from the disk again")
    void includedFileSavedAs() throws IOException {
        this.part.sourceProperty().set(".text\n");
        assertEquals(1, this.main.getParsedProgram().code().size());

        this.part.saveFile(this.dir.resolve("copy.s"));

        assertEquals(2, this.main.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("Save As onto an included file updates the program that includes it")
    void savedAsIncludedFile() throws IOException {
        this.buffers.remove(this.part);
        final var other = editor("other.s", ".text\ntrap 1\ntrap 2\n");

        other.saveFile(this.part.getFile());

        assertEquals(3, this.main.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("a changed, deleted or created file that is included but not open updates the program")
    void unopenedIncludeChanged() throws IOException {
        this.buffers.remove(this.part);
        final var file = this.part.getFile();

        Files.writeString(file, ".text\ntrap 1\ntrap 2\n");
        checkIncludes();
        assertEquals(3, this.main.getParsedProgram().code().size());

        Files.delete(file);
        checkIncludes();
        assertEquals(1, this.main.getDiagnostics().size());

        Files.writeString(file, ".text\ntrap 1\n");
        checkIncludes();
        assertEquals(0, this.main.getDiagnostics().size());
        assertEquals(2, this.main.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("an included file that becomes unreadable is reported until it can be read again")
    void unopenedIncludeUnreadable() throws IOException {
        this.buffers.remove(this.part);
        Files.write(this.part.getFile(), new byte[] { (byte) 0xFC });
        checkIncludes();
        assertEquals(1, this.main.getDiagnostics().size());

        final var parsed = this.main.getParsedProgram();
        checkIncludes();
        assertSame(parsed, this.main.getParsedProgram());

        Files.writeString(this.part.getFile(), ".text\n");
        checkIncludes();
        assertEquals(0, this.main.getDiagnostics().size());
    }

    @Test
    @DisplayName("a change in a file that an included file includes is noticed")
    void nestedIncludeChanged() throws IOException {
        this.buffers.remove(this.part);
        final var nested = Files.writeString(this.dir.resolve("nested.s"), ".text\ntrap 1\n");
        Files.writeString(this.part.getFile(), ".include \"nested.s\"\n");
        checkIncludes();

        Files.writeString(nested, ".text\ntrap 1\ntrap 2\n");
        checkIncludes();

        assertEquals(3, this.main.getParsedProgram().code().size());
    }

    @Test
    @DisplayName("the compiled program is kept if no included file changed or the changed one is open")
    void includesUnchanged() throws IOException {
        this.main.compile();
        Files.writeString(this.part.getFile(), ".text\n");
        checkIncludes();
        assertNotNull(this.main.getCompiledProgram());

        this.buffers.remove(this.part);
        this.main.compile();
        checkIncludes();
        assertNotNull(this.main.getCompiledProgram());
    }

    @Test
    @DisplayName("included files that do not answer block nothing and are checked once more afterwards")
    void slowIncludes() throws IOException {
        this.buffers.remove(this.part);
        final var waiting = new ArrayList<Runnable>();
        Files.writeString(this.part.getFile(), ".text\ntrap 1\ntrap 2\n");
        for (var i = 0; i < 3; i++) {
            this.main.checkIncludes(waiting::add, Runnable::run);
        }
        assertEquals(1, waiting.size());

        waiting.getFirst().run();
        assertEquals(3, this.main.getParsedProgram().code().size());
        assertEquals(2, waiting.size());
        waiting.getLast().run();
        assertEquals(2, waiting.size());
    }

    @Test
    @DisplayName("a program that was compiled during the check is kept")
    void compiledDuringCheck() throws IOException {
        this.buffers.remove(this.part);
        final var results = new ArrayList<Runnable>();
        Files.writeString(this.part.getFile(), ".text\ntrap 1\ntrap 2\n");
        this.main.checkIncludes(Runnable::run, results::add);
        Files.writeString(this.part.getFile(), ".text\n");
        this.main.compile();

        results.getFirst().run();

        assertNotNull(this.main.getCompiledProgram());
    }

    private void checkIncludes() {
        this.main.checkIncludes(Runnable::run, Runnable::run);
    }

    private EditorViewModel editor(final String fileName, final String source) throws IOException {
        final var editor = new EditorViewModel();
        editor.setBufferProvider(this.buffers);
        editor.sourceProperty().set(source);
        editor.saveFile(this.dir.resolve(fileName));
        this.buffers.add(editor);
        return editor;
    }
}
