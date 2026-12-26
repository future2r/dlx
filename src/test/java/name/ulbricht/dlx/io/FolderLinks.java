package name.ulbricht.dlx.io;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

/// Creates links to folders for tests.
public final class FolderLinks {

    /// Creates a link to a folder. Windows allows a junction without special rights, but not a
    /// symbolic link.
    ///
    /// @param link   the path of the new link
    /// @param folder the existing folder
    /// @return the path of the link
    public static Path create(final Path link, final Path folder) throws Exception {
        if (System.getProperty("os.name").startsWith("Windows")) {
            final var process = new ProcessBuilder("cmd", "/c", "mklink", "/J", link.toString(), folder.toString())
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            assertEquals(0, process.waitFor());
            return link;
        }
        return Files.createSymbolicLink(link, folder);
    }

    private FolderLinks() {
        // Private constructor to prevent instantiation.
    }
}
