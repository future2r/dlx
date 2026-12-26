package name.ulbricht.dlx.ui.view.editor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import name.ulbricht.dlx.io.SourceFile;

/// What was found on the disk for the file of an editor. Finding it out can take a long time, such
/// as on a network drive without a connection.
///
/// @param canonical   the canonical path, or `null` if the folder of the file is out of reach
/// @param missing     whether the file does not exist
/// @param regularFile whether there is a file, and not something else or nothing that can be reached
/// @param content     the content of the file, or `null` if it cannot be read as text
/// @param bytes       the bytes of a file that cannot be read as text, or `null`
record FileState(Path canonical, boolean missing, boolean regularFile, String content, byte[] bytes) {

    private static final System.Logger LOG = System.getLogger(FileState.class.getName());

    /// Looks for a file on the disk.
    ///
    /// @param file the path to the file
    /// @return the state of the file
    static FileState read(final Path file) {
        // Without its folder, such as on a disconnected drive, the path cannot be resolved
        final var canonical = Files.exists(file.toAbsolutePath().getParent()) ? SourceFile.canonicalPath(file) : null;
        final var regularFile = Files.isRegularFile(file);
        final var content = regularFile ? readContent(file) : null;
        final var bytes = regularFile && content == null ? readBytes(file) : null;
        return new FileState(canonical, Files.notExists(file), regularFile, content, bytes);
    }

    /// {@return the bytes of a file, or `null` if it cannot be read}
    private static byte[] readBytes(final Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (final IOException ex) {
            LOG.log(System.Logger.Level.DEBUG, "Cannot read " + file, ex);
            return null;
        }
    }

    /// {@return the content of a file, or `null` if it cannot be read}
    private static String readContent(final Path file) {
        try {
            return SourceFile.read(file);
        } catch (final IOException ex) {
            LOG.log(System.Logger.Level.DEBUG, "Cannot read " + file, ex);
            return null;
        }
    }
}
