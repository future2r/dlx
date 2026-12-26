package name.ulbricht.dlx.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Source file")
final class SourceFileTest {

    @TempDir
    private Path dir;

    @Test
    @DisplayName("a byte order mark is removed on reading and not written again")
    void byteOrderMark() throws IOException {
        final var file = this.dir.resolve("bom.s");
        Files.writeString(file, "\uFEFF; Grüße\n");

        final var content = SourceFile.read(file);
        assertEquals("; Grüße\n", content);

        SourceFile.write(file, content);
        assertArrayEquals(Files.readAllBytes(Files.writeString(this.dir.resolve("plain.s"), "; Grüße\n")),
                Files.readAllBytes(file));
    }

    @Test
    @DisplayName("a file that is not encoded in UTF-8 is rejected with a clear message")
    void otherEncoding() throws IOException {
        final var file = Files.writeString(this.dir.resolve("latin.s"), "; Grüße\n", StandardCharsets.ISO_8859_1);

        final var exception = assertThrows(IOException.class, () -> SourceFile.read(file));

        assertEquals("The file is not encoded in UTF-8: " + file, exception.getMessage());
    }

    @Test
    @DisplayName("saving replaces the old file instead of writing into it and leaves no other files")
    void writeReplaces() throws IOException {
        final var file = Files.writeString(this.dir.resolve("file.s"), "old");
        // Still shows the old file after the name belongs to a new one
        final var old = Files.createLink(this.dir.resolve("old.s"), file);

        SourceFile.write(file, "new");

        assertEquals("new", Files.readString(file));
        assertEquals("old", Files.readString(old));
        assertEquals(Set.of(file, old), files());
    }

    @Test
    @DisplayName("a file that cannot be written is kept")
    void writeProtected() throws IOException {
        final var file = Files.writeString(this.dir.resolve("file.s"), "old");
        assumeTrue(file.toFile().setWritable(false) && !Files.isWritable(file), "Not for administrators on Linux");
        try {
            final var exception = assertThrows(AccessDeniedException.class, () -> SourceFile.write(file, "new"));

            assertEquals(file.toString(), exception.getMessage());
            assertEquals("old", Files.readString(file));
            assertEquals(Set.of(file), files());
        } finally {
            assertTrue(file.toFile().setWritable(true));
        }
    }

    @Test
    @DisplayName("mixed line ends are recognized")
    void mixedLineEnds() {
        for (final var content : new String[] { "", "a", "a\nb\n", "a\r\nb\r\n", "a\rb\r" }) {
            assertFalse(SourceFile.hasMixedLineEnds(content));
        }
        for (final var content : new String[] { "a\nb\r\n", "a\rb\n", "a\r\nb\r" }) {
            assertTrue(SourceFile.hasMixedLineEnds(content));
        }
    }

    private Set<Path> files() throws IOException {
        try (var files = Files.list(this.dir)) {
            return files.collect(Collectors.toSet());
        }
    }

    @Test
    @DisplayName("different spellings of a path have the same canonical path, even for a missing file")
    void canonicalPath() throws IOException {
        final var file = Files.createFile(this.dir.resolve("file.s"));
        Files.createDirectory(this.dir.resolve("sub"));

        for (final var name : new String[] { file.getFileName().toString(), "missing.s" }) {
            assertEquals(SourceFile.canonicalPath(this.dir.resolve(name)),
                    SourceFile.canonicalPath(this.dir.resolve("sub").resolve("..").resolve(name)));
        }
    }
}
