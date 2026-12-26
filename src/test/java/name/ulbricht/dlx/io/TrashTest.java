package name.ulbricht.dlx.io;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// The tests run headless, where the system has no trash.
@SuppressWarnings("static-method")
@DisplayName("Trash")
final class TrashTest {

    @Test
    @DisplayName("that is missing makes files and empty folders disappear at once")
    void withoutTrash(@TempDir final Path dir) throws IOException {
        final var folder = Files.createDirectory(dir.resolve("lib"));
        final var file = Files.createFile(folder.resolve("part.s"));

        assertFalse(Trash.accepts(file));
        assertThrows(DirectoryNotEmptyException.class, () -> Trash.delete(folder));
        assertTrue(Files.exists(file));
        Trash.delete(file);
        Trash.delete(folder);
        assertFalse(Files.exists(folder));
        assertThrows(NoSuchFileException.class, () -> Trash.delete(file));
    }

    @Test
    @DisplayName("a drive without the folder of the recycle bin has none")
    void recycleBin(@TempDir final Path dir) throws IOException {
        assertFalse(Trash.hasRecycleBin(dir));

        Files.createDirectory(dir.resolve("$Recycle.Bin"));
        assertTrue(Trash.hasRecycleBin(dir));
    }
}
