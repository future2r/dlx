package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import name.ulbricht.dlx.util.TextPosition;

/// The matches in a file or an open editor.
///
/// @param editorId identifier of the editor that was searched, or `null` if the file was read from the disk
/// @param file     path of the file, or `null` if the text of the editor was never saved
/// @param name     the name to show
/// @param matches  the matches in the order of the source
public record SearchResult(UUID editorId, Path file, String name, List<Match> matches) {

    /// A match with the line it was found in.
    ///
    /// @param position the position of the match
    /// @param line     the line, without the spaces around it
    public record Match(TextPosition position, String line) {

        /// Validates the record components.
        public Match {
            requireNonNull(position);
            requireNonNull(line);
        }
    }

    /// Validates the record components and copies the list.
    public SearchResult {
        requireNonNull(name);
        matches = List.copyOf(matches);
    }
}
