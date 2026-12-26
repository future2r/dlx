package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import name.ulbricht.dlx.util.TextPosition;

/// A register operand, referring to one of the 32 general-purpose registers.
///
/// @param pos    its source position
/// @param number the register index, 0–31
public record RegisterOperand(TextPosition pos, int number) implements Operand {

    /// Validates the record components.
    public RegisterOperand {
        requireNonNull(pos, "pos must not be null");
    }
}
