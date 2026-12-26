package name.ulbricht.dlx.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Source folder")
final class SourceFolderTest {

    @TempDir
    private Path dir;

    @ParameterizedTest
    @CsvSource({ "main, main.s", "main.s, main.s", "Main.ASM, Main.ASM", "' a b ', a b.s", "notes.txt, notes.txt.s" })
    @DisplayName("a file name gets a missing extension")
    void fileName(final String text, final String name) {
        assertEquals(Optional.of(name), SourceFolder.toFileName(text, ".s"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", " ", ".", "..", ".git", "a.", "a/b", "/a", "a/", "a\0b" })
    @DisplayName("a text that is not a single visible name is rejected")
    void invalidName(final String text) {
        assertEquals(Optional.empty(), SourceFolder.toFolderName(text));
        assertEquals(Optional.empty(), SourceFolder.toFileName(text, ".s"));
    }

    @Test
    @DisplayName("a file is renamed, also if only the case of its name changes")
    void rename() throws IOException {
        final var file = Files.writeString(this.dir.resolve("a.s"), "text");

        SourceFolder.rename(file, this.dir.resolve("A.s"));
        assertEquals(List.of("A.s"), names());
        SourceFolder.rename(this.dir.resolve("A.s"), this.dir.resolve("b.s"));

        assertEquals(List.of("b.s"), names());
        assertEquals("text", Files.readString(this.dir.resolve("b.s")));
    }

    @Test
    @DisplayName("a folder is renamed as soon as a file in it is not being read any more")
    void renameWhileReading() throws Exception {
        final var folder = Files.createDirectory(this.dir.resolve("lib"));
        final var file = Files.writeString(folder.resolve("a.s"), "text");
        final var reading = Files.newByteChannel(file);
        final var reader = Thread.ofPlatform().start(() -> {
            try (reading) {
                Thread.sleep(300);
            } catch (final InterruptedException | IOException ex) {
                throw new IllegalStateException(ex);
            }
        });

        SourceFolder.rename(folder, this.dir.resolve("other"));

        reader.join();
        assertEquals(List.of("other"), names());
    }

    @Test
    @DisplayName("renaming never replaces another file")
    void renameToExisting() throws IOException {
        final var file = Files.writeString(this.dir.resolve("a.s"), "a");
        final var other = Files.writeString(this.dir.resolve("b.s"), "b");

        assertThrows(FileAlreadyExistsException.class, () -> SourceFolder.rename(file, other));

        assertEquals("a", Files.readString(file));
        assertEquals("b", Files.readString(other));
    }

    @Test
    @DisplayName("the location of a link is not the one of its target")
    void location() throws Exception {
        final var target = Files.createDirectory(this.dir.resolve("target"));
        final var link = FolderLinks.create(this.dir.resolve("link"), target);

        assertEquals(this.dir.toRealPath().resolve("link"), SourceFolder.locationOf(link));
        assertEquals(target.toRealPath().resolve("a.s"), SourceFolder.locationOf(link.resolve("a.s")));
    }

    private List<String> names() throws IOException {
        try (var files = Files.list(this.dir)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }
}
