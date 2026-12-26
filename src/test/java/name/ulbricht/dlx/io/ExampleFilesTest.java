package name.ulbricht.dlx.io;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@SuppressWarnings("static-method")
@DisplayName("Example files")
final class ExampleFilesTest {

    @ParameterizedTest
    @CsvSource({ "app.exe, examples", "Contents/MacOS/app, Contents/examples", "bin/app, lib/examples" })
    @DisplayName("are the sources in the folder that belongs to the launcher")
    void launcher(final String launcher, final String folder, @TempDir final Path dir) throws IOException {
        final var examples = Files.createDirectories(dir.resolve(folder));
        final var second = Files.createFile(examples.resolve("b.s"));
        final var first = Files.createFile(examples.resolve("a.s"));
        Files.createFile(examples.resolve("readme.txt"));

        assertEquals(List.of(first, second), ExampleFiles.find(dir.resolve(launcher), dir.resolve("project")));
    }

    @Test
    @DisplayName("can be missing")
    void missing(@TempDir final Path dir) {
        assertEquals(List.of(), ExampleFiles.find(dir.resolve("app.exe"), dir));
        assertEquals(List.of(), ExampleFiles.find(null, dir));
    }

    @Test
    @DisplayName("are found in the project")
    void project() {
        final var folder = Path.of("assets/examples").toAbsolutePath();
        final var files = ExampleFiles.find();
        assertEquals(List.of(folder.resolve("hello.s")), files.subList(0, 1));
    }
}
