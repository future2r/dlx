package name.ulbricht.dlx.io;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/// Finds the example programs that are delivered with the application.
public final class ExampleFiles {

    // Set by the launcher that jpackage creates
    private static final String LAUNCHER_PROPERTY = "jpackage.app-path";
    private static final String FOLDER_NAME = "examples";

    /// {@return the example programs, sorted by name, or an empty list if there are none}
    public static List<Path> find() {
        return find(Optional.ofNullable(System.getProperty(LAUNCHER_PROPERTY)).map(Path::of).orElse(null),
                Path.of("").toAbsolutePath());
    }

    /// Finds the example programs where jpackage puts them, which depends on the platform, or without
    /// a launcher in the project.
    ///
    /// @param launcher the launcher of the application, or `null` if it was started without one
    /// @param project  the folder of the project
    /// @return the example programs, sorted by name
    static List<Path> find(final Path launcher, final Path project) {
        requireNonNull(project);
        // Next to the launcher on Windows, in Contents on macOS and in lib on Linux
        final var parents = launcher == null ? Stream.of(project.resolve("assets"))
                : Stream.of("", "..", "../lib").map(launcher.resolveSibling("")::resolve);
        return parents.map(parent -> parent.resolve(FOLDER_NAME).normalize()).filter(Files::isDirectory).findFirst()
                .map(ExampleFiles::list).orElse(List.of());
    }

    private static List<Path> list(final Path folder) {
        try (var files = Files.list(folder)) {
            return files.filter(SourceFile::isSourceFile).sorted().toList();
        } catch (IOException _) {
            // The application works without them
            return List.of();
        }
    }

    private ExampleFiles() {
        // Private constructor to prevent instantiation.
    }
}
