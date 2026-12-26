package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import name.ulbricht.dlx.util.TextPosition;

/// A label reference operand, used as the target of branch and jump
/// instructions.
///
/// @param pos  its source position
/// @param name the label name, lowercase
public record LabelOperand(TextPosition pos, String name) implements Operand {

    /// Validates the record components.
    public LabelOperand {
        requireNonNull(pos, "pos must not be null");
        requireNonNull(name, "name must not be null");
    }
}
