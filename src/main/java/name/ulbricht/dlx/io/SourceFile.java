package name.ulbricht.dlx.io;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/// Utility class for reading and writing source files.
public final class SourceFile {

    /// The default file extension for source files.
    public static final String FILE_EXTENSION = ".s";

    /// All file extensions for source files, the default one first.
    public static final List<String> FILE_EXTENSIONS = List.of(FILE_EXTENSION, ".asm");

    private static final String BYTE_ORDER_MARK = "\uFEFF";

    /// Reads the content of a source file in UTF-8. A byte order mark is not part of the
    /// content.
    ///
    /// @param file the path to the source file
    /// @return the content of the source file
    /// @throws IOException if an I/O error occurs or the file is not encoded in UTF-8
    public static String read(final Path file) throws IOException {
        requireNonNull(file);

        try {
            final var content = Files.readString(file);
            return content.startsWith(BYTE_ORDER_MARK) ? content.substring(BYTE_ORDER_MARK.length()) : content;
        } catch (final CharacterCodingException ex) {
            throw new IOException("The file is not encoded in UTF-8: " + file, ex);
        }
    }

    /// Writes content to a source file in UTF-8 without a byte order mark. An existing file
    /// is replaced only after the content was written completely.
    ///
    /// @param file    the path to the source file
    /// @param content the content to write
    /// @throws IOException if an I/O error occurs
    public static void write(final Path file, final String content) throws IOException {
        requireNonNull(file);
        requireNonNull(content);

        if (!Files.isRegularFile(file)) {
            Files.writeString(file, content);
            return;
        }
        if (!Files.isWritable(file)) {
            throw new AccessDeniedException(file.toString());
        }

        // Keeps a symbolic link and the permissions of the file
        final var target = file.toRealPath();
        final var temporary = Files.createTempFile(target.getParent(), target.getFileName().toString(), ".tmp");
        try {
            Files.copy(target, temporary, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            Files.writeString(temporary, content);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /// Returns a path that is equal for all spellings of the same file. A file that does
    /// not exist gets its absolute path.
    ///
    /// @param file the path to the source file
    /// @return the canonical path
    public static Path canonicalPath(final Path file) {
        requireNonNull(file);

        try {
            return file.toRealPath();
        } catch (IOException _) {
            return file.toAbsolutePath().normalize();
        }
    }

    /// Private constructor to prevent instantiation.
    private SourceFile() {
    }
}
