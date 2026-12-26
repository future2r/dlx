package name.ulbricht.dlx.io;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.CharBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/// Utility class for reading and writing source files.
public final class SourceFile {

    /// The default file extension for source files.
    public static final String FILE_EXTENSION = ".s";

    /// All file extensions for source files, the default one first.
    public static final List<String> FILE_EXTENSIONS = List.of(FILE_EXTENSION, ".asm");

    private static final String BYTE_ORDER_MARK = "\uFEFF";
    private static final Pattern LINE_END = Pattern.compile("\r\n|\n|\r");

    private static final int MOVE_ATTEMPTS = 5;
    private static final long MOVE_PAUSE_MILLIS = 20;

    /// {@return whether the name of a file has the extension of a source file}
    ///
    /// @param file the path to the file
    public static boolean isSourceFile(final Path file) {
        final var name = file.toString().toLowerCase(Locale.ROOT);
        return FILE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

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
    /// is replaced only after the content has completely arrived on the disk.
    ///
    /// @param file    the path to the source file
    /// @param content the content to write
    /// @throws IOException if an I/O error occurs
    public static void write(final Path file, final String content) throws IOException {
        requireNonNull(file);
        requireNonNull(content);

        if (!Files.isRegularFile(file)) {
            writeThrough(file, content);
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
            writeThrough(temporary, content);
            replace(temporary, target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /// Writes the content and waits until it is on the disk, so that a crash cannot leave an
    /// empty file under the name of the old one.
    private static void writeThrough(final Path file, final String content) throws IOException {
        final var bytes = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(content));
        try (var channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            while (bytes.hasRemaining()) {
                channel.write(bytes);
            }
            channel.force(true);
        }
    }

    /// Replaces the target by the temporary file. Windows denies this for a moment while another
    /// program, such as a virus scanner, reads the target, so it is tried several times.
    private static void replace(final Path temporary, final Path target) throws IOException {
        retryWhileDenied(MOVE_ATTEMPTS, () -> move(temporary, target));
    }

    /// Moving a file or folder.
    @FunctionalInterface
    interface Move {

        /// Moves the file or folder.
        ///
        /// @throws IOException if an I/O error occurs
        void run() throws IOException;
    }

    /// Tries a move again as long as it is denied. The pause before every attempt is a bit longer
    /// than the one before.
    ///
    /// @param attempts how many times to try it
    /// @param move     the move
    /// @throws IOException if the last attempt is denied or another I/O error occurs
    static void retryWhileDenied(final int attempts, final Move move) throws IOException {
        for (var attempt = 1;; attempt++) {
            try {
                move.run();
                return;
            } catch (final AccessDeniedException ex) {
                if (attempt == attempts) {
                    throw ex;
                }
                try {
                    Thread.sleep(MOVE_PAUSE_MILLIS * attempt);
                } catch (InterruptedException _) {
                    Thread.currentThread().interrupt();
                    throw ex;
                }
            }
        }
    }

    private static void move(final Path temporary, final Path target) throws IOException {
        try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException _) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /// {@return whether the content has more than one kind of line end}
    ///
    /// @param content the content of a source file
    public static boolean hasMixedLineEnds(final String content) {
        return LINE_END.matcher(content).results().map(MatchResult::group).distinct().count() > 1;
    }

    /// Returns a path that is equal for all spellings of the same file, even if the file
    /// does not exist any more. Without its folder, the file gets its absolute path.
    ///
    /// @param file the path to the source file
    /// @return the canonical path
    public static Path canonicalPath(final Path file) {
        requireNonNull(file);

        try {
            return file.toRealPath();
        } catch (IOException _) {
            final var absolute = file.toAbsolutePath().normalize();
            try {
                return absolute.getParent() == null ? absolute
                        : absolute.getParent().toRealPath().resolve(absolute.getFileName());
            } catch (IOException _) {
                return absolute;
            }
        }
    }

    /// Private constructor to prevent instantiation.
    private SourceFile() {
    }
}
