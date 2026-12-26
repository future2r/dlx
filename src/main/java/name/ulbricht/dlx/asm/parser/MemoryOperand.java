package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import name.ulbricht.dlx.util.TextPosition;

/// A memory operand with an integer byte offset and a base register.
///
/// Represents the `offset(Rbase)` addressing mode where the offset is an integer
/// literal, e.g. `100(r0)`.
///
/// @param pos         the source position of the offset
/// @param offset      the signed byte offset
/// @param hexadecimal whether the offset is written in hexadecimal, usually as a bit
///                    pattern
/// @param baseReg     the base register index, 0–31
public record MemoryOperand(TextPosition pos, int offset, boolean hexadecimal, int baseReg) implements Operand {

    /// Validates the record components.
    public MemoryOperand {
        requireNonNull(pos, "pos must not be null");
    }
}
