package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.UUID;

/// The current text of an open editor, which may not be saved yet.
///
/// @param editorId  identifier of the editor
/// @param name      the name to show
/// @param canonical canonical path of the file, or `null` if the text was never saved
/// @param source    the text
public record OpenSource(UUID editorId, String name, Path canonical, String source) {

    /// Validates the record components.
    public OpenSource {
        requireNonNull(editorId);
        requireNonNull(name);
        requireNonNull(source);
    }
}
