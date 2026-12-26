package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import name.ulbricht.dlx.util.TextPosition;

/// An integer immediate operand.
///
/// @param pos         its source position
/// @param value       the integer value of the immediate
/// @param hexadecimal whether it is written in hexadecimal, usually as a bit pattern
public record ImmediateOperand(TextPosition pos, int value, boolean hexadecimal) implements Operand {

    /// Validates the record components.
    public ImmediateOperand {
        requireNonNull(pos, "pos must not be null");
    }
}
