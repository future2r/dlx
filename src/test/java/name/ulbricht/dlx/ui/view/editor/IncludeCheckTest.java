package name.ulbricht.dlx.ui.view.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Include check")
final class IncludeCheckTest {

    @TempDir
    private Path dir;

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @DisplayName("a file on a disconnected drive does not count as deleted")
    void disconnectedDrive() {
        final var drive = IntStream.rangeClosed('D', 'Z').mapToObj(letter -> Path.of((char) letter + ":\\"))
                .filter(Files::notExists).findFirst().orElseThrow();

        assertEquals(0, countChanges(drive.resolve("folder").resolve("part.s")));
    }

    @Test
    @DisplayName("a file whose folder was deleted counts as deleted")
    void deletedFolder() {
        assertEquals(1, countChanges(this.dir.toAbsolutePath().resolve("folder").resolve("part.s")));
    }

    private static int countChanges(final Path file) {
        final var changes = new AtomicInteger();
        final var check = new IncludeCheck(_ -> false, changes::incrementAndGet);
        check.setFiles(Map.of(file, Optional.of(".text\n")));
        check.start(Runnable::run, Runnable::run);
        return changes.get();
    }
}
