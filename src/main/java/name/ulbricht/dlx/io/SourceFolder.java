package name.ulbricht.dlx.io;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/// Utility class for reading, creating, renaming and deleting the files and folders of a program.
public final class SourceFolder {

    // Together the attempts take about two seconds
    private static final int RENAME_ATTEMPTS = 14;

    /// A folder or source file in a folder.
    ///
    /// @param path   its path
    /// @param folder whether it is a folder
    public record Entry(Path path, boolean folder) {

        // Without the upper and lower case, but still with a fixed order of names that differ only in it
        private static final Comparator<Entry> ORDER = Comparator
                .comparing((final Entry entry) -> Boolean.valueOf(!entry.folder))
                .thenComparing(entry -> nameOf(entry.path).toLowerCase(Locale.ROOT))
                .thenComparing(entry -> nameOf(entry.path));

        /// Validates the record components.
        public Entry {
            requireNonNull(path);
        }
    }

    /// Reads the content of a folder without other files, hidden folders and links that lead back.
    ///
    /// @param folder the path of the folder
    /// @return the folders, followed by the source files, each sorted by name
    /// @throws IOException if the folder cannot be read
    public static List<Entry> list(final Path folder) throws IOException {
        final var result = new ArrayList<Entry>();
        try (var entries = Files.newDirectoryStream(folder)) {
            for (final var entry : entries) {
                final var isFolder = Files.isDirectory(entry);
                if (isFolder ? !isHidden(entry) && !leadsBack(entry, folder) : SourceFile.isSourceFile(entry)) {
                    result.add(new Entry(entry, isFolder));
                }
            }
        } catch (final DirectoryIteratorException ex) {
            throw ex.getCause();
        }
        result.sort(Entry.ORDER);
        return result;
    }

    /// Finds all source files in a folder and its subfolders. Links can lead to the same file or
    /// folder again, but everything is found only once.
    ///
    /// @param folder       the path of the folder
    /// @param stopped      tells whether no more files are needed
    /// @param onFile       receives the path and the canonical path of each file
    /// @param onUnreadable receives each folder that cannot be read, and the reason
    public static void walk(final Path folder, final BooleanSupplier stopped, final BiConsumer<Path, Path> onFile,
            final BiConsumer<Path, IOException> onUnreadable) {
        requireNonNull(folder);
        requireNonNull(stopped);
        requireNonNull(onFile);
        requireNonNull(onUnreadable);

        walk(folder, stopped, onFile, onUnreadable, new HashSet<>());
    }

    private static void walk(final Path folder, final BooleanSupplier stopped, final BiConsumer<Path, Path> onFile,
            final BiConsumer<Path, IOException> onUnreadable, final Set<Path> visited) {
        if (stopped.getAsBoolean() || !visited.add(SourceFile.canonicalPath(folder))) {
            return;
        }
        final List<Entry> entries;
        try {
            entries = list(folder);
        } catch (final IOException ex) {
            onUnreadable.accept(folder, ex);
            return;
        }
        for (final var entry : entries) {
            if (entry.folder()) {
                walk(entry.path(), stopped, onFile, onUnreadable, visited);
            } else if (!stopped.getAsBoolean()) {
                final var canonical = SourceFile.canonicalPath(entry.path());
                if (visited.add(canonical)) {
                    onFile.accept(entry.path(), canonical);
                }
            }
        }
    }

    /// {@return whether an entry is a link to the folder that contains it or to a parent of that
    /// folder, so that its content would never end}
    private static boolean leadsBack(final Path entry, final Path folder) {
        try {
            final var attributes = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            // A junction on Windows is not a symbolic link, but something other
            return (attributes.isSymbolicLink() || attributes.isOther())
                    && folder.toRealPath().startsWith(entry.toRealPath());
        } catch (IOException _) {
            return false;
        }
    }

    private static boolean isHidden(final Path path) {
        try {
            return nameOf(path).startsWith(".") || Files.isHidden(path);
        } catch (IOException _) {
            return false;
        }
    }

    /// Returns the name of a folder or file; the root of a drive has only its path.
    ///
    /// @param path the path of the folder or file
    /// @return the name
    public static String nameOf(final Path path) {
        return path.getFileName() == null ? path.toString() : path.getFileName().toString();
    }

    /// Turns a text into the name of a source file. A missing extension is added.
    ///
    /// @param text      the text the user entered
    /// @param extension the extension to add, with the dot
    /// @return the name, or empty if the text is not a valid name
    public static Optional<String> toFileName(final String text, final String extension) {
        requireNonNull(extension);
        return toFolderName(text)
                .map(name -> SourceFile.isSourceFile(Path.of(name)) ? name : name + extension);
    }

    /// Turns a text into the name of a folder. Names that begin with a dot are not valid, because
    /// they belong to hidden folders.
    ///
    /// @param text the text the user entered
    /// @return the name, or empty if the text is not a valid name
    public static Optional<String> toFolderName(final String text) {
        final var name = text.strip();
        // Windows removes a dot at the end without a message
        if (name.isEmpty() || name.startsWith(".") || name.endsWith(".")) {
            return Optional.empty();
        }
        try {
            final var path = Path.of(name);
            return path.getRoot() == null && path.getNameCount() == 1 && path.toString().equals(name)
                    ? Optional.of(name) : Optional.empty();
        } catch (InvalidPathException _) {
            return Optional.empty();
        }
    }

    /// Returns the canonical place of a file or folder. Unlike [SourceFile#canonicalPath], it does
    /// not follow the entry itself if that is a link.
    ///
    /// @param path the path of a file or folder, not the root of a drive
    /// @return its name in the canonical path of its folder
    public static Path locationOf(final Path path) {
        final var absolute = path.toAbsolutePath().normalize();
        return SourceFile.canonicalPath(absolute.getParent()).resolve(absolute.getFileName());
    }

    /// Renames a file or folder. An existing file or folder is never replaced. Windows denies
    /// renaming a folder while something in it is being read, also by this application, so it is
    /// tried several times.
    ///
    /// @param source the current path
    /// @param target the new path in the same folder
    /// @throws IOException if the target exists already or an I/O error occurs
    public static void rename(final Path source, final Path target) throws IOException {
        requireNonNull(source);
        requireNonNull(target);

        if (!isCaseChange(source, target)) {
            move(source, target);
            return;
        }
        // Java does nothing if both names mean the same file
        final var temporary = source.resolveSibling(UUID.randomUUID().toString());
        move(source, temporary);
        try {
            move(temporary, target);
        } catch (final IOException ex) {
            move(temporary, source);
            throw ex;
        }
    }

    private static void move(final Path source, final Path target) throws IOException {
        SourceFile.retryWhileDenied(RENAME_ATTEMPTS, () -> Files.move(source, target));
    }

    private static boolean isCaseChange(final Path source, final Path target) throws IOException {
        final var oldName = source.getFileName().toString();
        final var newName = target.getFileName().toString();
        return !oldName.equals(newName) && oldName.equalsIgnoreCase(newName)
                && Files.exists(target) && Files.isSameFile(source, target);
    }

    private SourceFolder() {
        // Private constructor to prevent instantiation.
    }
}
