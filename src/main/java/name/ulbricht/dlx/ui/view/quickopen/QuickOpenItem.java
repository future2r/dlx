package name.ulbricht.dlx.ui.view.quickopen;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.Locale;

import name.ulbricht.dlx.io.SourceFolder;

/// A file that can be opened.
///
/// @param file     the path of the file
/// @param name     the name of the file
/// @param location the folder of the file, relative to the open folder if possible; can be empty
record QuickOpenItem(Path file, String name, String location) {

    /// The rank of a file that does not match.
    static final int NO_MATCH = Integer.MAX_VALUE;

    /// Validates the record components.
    QuickOpenItem {
        requireNonNull(file);
        requireNonNull(name);
        requireNonNull(location);
    }

    /// Creates an item.
    ///
    /// @param file   the path of the file
    /// @param folder the open folder, or `null` for none
    /// @return the item
    static QuickOpenItem of(final Path file, final Path folder) {
        final var shown = folder != null && file.startsWith(folder) ? folder.relativize(file) : file;
        return new QuickOpenItem(file, SourceFolder.nameOf(file),
                shown.getParent() == null ? "" : shown.getParent().toString());
    }

    /// Compares the file with the text the user entered, without the upper and lower case.
    ///
    /// @param query a part of the name or of the path, with any kind of slashes
    /// @return the rank of the file, where the lowest one is the best, or [#NO_MATCH]
    int rank(final String query) {
        final var text = normalize(query.strip());
        final var fileName = normalize(this.name);
        if (fileName.startsWith(text)) {
            return 0;
        }
        if (fileName.contains(text)) {
            return 1;
        }
        return normalize(this.location + "/" + this.name).contains(text) ? 2 : NO_MATCH;
    }

    private static String normalize(final String text) {
        return text.replace('\\', '/').toLowerCase(Locale.ROOT);
    }
}
