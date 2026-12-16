package name.ulbricht.dlx.asm.parser;

/// An integer immediate operand.
///
/// @param value       the integer value of the immediate
/// @param hexadecimal whether it is written in hexadecimal, usually as a bit pattern
public record ImmediateOperand(int value, boolean hexadecimal) implements Operand {
}
