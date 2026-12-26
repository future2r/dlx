package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import java.util.UUID;

import name.ulbricht.dlx.util.TextPosition;

/// The definition of a label. It can be on a line before its instruction or data declaration, and
/// even in another source unit.
///
/// @param sourceId identifier of the source unit the label was parsed from
/// @param name     the label name, lowercase
/// @param pos      its source position, with its length
public record LabelDefinition(UUID sourceId, String name, TextPosition pos) {

    /// Validates the record components.
    public LabelDefinition {
        requireNonNull(sourceId, "sourceId must not be null");
        requireNonNull(name, "name must not be null");
        requireNonNull(pos, "pos must not be null");
    }
}
