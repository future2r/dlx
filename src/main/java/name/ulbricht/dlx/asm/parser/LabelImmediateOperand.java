package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import name.ulbricht.dlx.util.TextPosition;

/// An immediate operand whose value is the address of a label.
///
/// Used by instructions that load an address into a register, e.g.
/// `addi r1, r0, str` or the pair `lhi r1, str` and `ori r1, r1, str`.
/// The label is resolved to a concrete address by the compiler: `lhi` gets the
/// upper 16 bits, all other instructions the lower 16 bits.
///
/// @param pos  its source position
/// @param name the referenced label name, lowercase
public record LabelImmediateOperand(TextPosition pos, String name) implements Operand {

    /// Validates the record components.
    public LabelImmediateOperand {
        requireNonNull(pos, "pos must not be null");
        requireNonNull(name, "name must not be null");
    }
}
