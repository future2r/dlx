package name.ulbricht.dlx.asm.parser;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.Instruction;
import name.ulbricht.dlx.asm.lexer.CommaToken;
import name.ulbricht.dlx.asm.lexer.DirectiveToken;
import name.ulbricht.dlx.asm.lexer.InstructionToken;
import name.ulbricht.dlx.asm.lexer.IntLiteralToken;
import name.ulbricht.dlx.asm.lexer.LabelDefinitionToken;
import name.ulbricht.dlx.asm.lexer.LabelReferenceToken;
import name.ulbricht.dlx.asm.lexer.LeftParenToken;
import name.ulbricht.dlx.asm.lexer.RegisterToken;
import name.ulbricht.dlx.asm.lexer.RightParenToken;
import name.ulbricht.dlx.asm.lexer.StringLiteralToken;
import name.ulbricht.dlx.asm.lexer.Token;
import name.ulbricht.dlx.asm.linker.LinkedProgram;
import name.ulbricht.dlx.util.TextPosition;

/// DLX assembler parser.
///
/// Consumes a [LinkedProgram] produced by
/// [name.ulbricht.dlx.asm.linker.Linker] and builds a [ParsedProgram] that
/// groups all data declarations and all instructions into separate merged
/// sections.
///
/// Multiple `.data` and `.text` segment switches are handled transparently;
/// their contents are merged into the respective section lists. The section of
/// an element only depends on whether it is a data declaration or an
/// instruction, not on the current segment.
///
/// A label belongs to the instruction or data declaration on the same line or on
/// the next line that is not empty. A label without such an element is ignored
/// and reported as a warning.
///
/// Lines may originate from different source units when the master file
/// included others. The parser stamps every parsed element and every
/// diagnostic with the originating
/// [name.ulbricht.dlx.asm.linker.SourceUnit#id] so downstream stages can keep
/// cross-file attribution.
///
/// Error recovery is line-oriented: when a parse error occurs on a line the
/// remainder of that line is discarded and parsing continues from the next line.
public final class Parser {

    private static final System.Logger LOG = System.getLogger(Parser.class.getName());

    /// Creates a new Parser.
    public Parser() {
    }

    private List<ParsedDataDeclaration> data;
    private List<ParsedInstruction> code;
    private List<Diagnostic> diagnostics;
    private LabelDefinition pendingLabel;
    private UUID currentSourceId;

    /// Parses the linker's output into a [ParsedProgram].
    ///
    /// Iterates the linked lines in order and stamps each parsed element with
    /// the corresponding entry from [LinkedProgram#lineSourceIds] so the
    /// compiler can later attribute its diagnostics to the originating file.
    ///
    /// The returned program's diagnostic list contains only parser-emitted
    /// diagnostics. Callers that need lexer or linker diagnostics should read
    /// them from [LinkedProgram#diagnostics] directly.
    ///
    /// @param linked the linked program to parse
    /// @return the parsed program with merged data and code sections and diagnostics
    public ParsedProgram parse(final LinkedProgram linked) {
        requireNonNull(linked, "linked must not be null");

        LOG.log(System.Logger.Level.DEBUG, "Starting parsing of program " + linked.masterId() + ".");

        this.data = new ArrayList<>();
        this.code = new ArrayList<>();
        this.diagnostics = new ArrayList<>();
        this.pendingLabel = null;

        final var lines = linked.linesByUnit();
        final var sourceIds = linked.lineSourceIds();
        for (var i = 0; i < lines.size(); i++) {
            this.currentSourceId = sourceIds.get(i);
            final var line = lines.get(i);
            if (!line.isEmpty()) {
                parseLine(line);
            }
        }
        warnUnattached(this.pendingLabel);

        final var errorCount = this.diagnostics.stream()
                .filter(d -> d.severity() == Diagnostic.Severity.ERROR).count();
        if (errorCount == 0) {
            LOG.log(System.Logger.Level.DEBUG,
                    "Parsing of program " + linked.masterId() + " completed successfully.");
        } else {
            LOG.log(System.Logger.Level.DEBUG,
                    "Parsing of program " + linked.masterId() + " completed with " + errorCount + " error(s).");
        }

        return new ParsedProgram(linked.masterId(), this.data, this.code, this.diagnostics);
    }

    private void parseLine(final List<Token> line) {
        var cursor = 0;

        // Optional leading label definition; it replaces a label pending from a
        // prior label-only line
        if (line.get(cursor) instanceof final LabelDefinitionToken ldt) {
            warnUnattached(this.pendingLabel);
            this.pendingLabel = new LabelDefinition(this.currentSourceId, ldt.name(), ldt.span());
            cursor++;
        }

        // Label-only line: defer the label to the next real line
        if (cursor == line.size()) {
            return;
        }

        final var label = this.pendingLabel;
        this.pendingLabel = null;

        final var token = line.get(cursor);
        final var rest = line.subList(cursor + 1, line.size());

        switch (token) {
            case final DirectiveToken dt when "data".equals(dt.name()) || "text".equals(dt.name()) -> {
                warnUnattached(label);
                parseSegment(dt, rest);
            }
            case final DirectiveToken dt -> parseDirective(label, dt, rest);
            case final InstructionToken it -> parseInstruction(label, it, rest);
            default -> addError("Unexpected token", token);
        }
    }

    private void warnUnattached(final LabelDefinition label) {
        if (label != null) {
            addDiagnostic(Diagnostic.Severity.WARNING, label.sourceId(), "Label '" + label.name()
                    + "' is ignored: no instruction or data declaration follows", label.pos());
        }
    }

    private void parseSegment(final DirectiveToken dt, final List<Token> rest) {
        // Segment switches: no operands expected
        if (!rest.isEmpty()) {
            addErrorWithoutLength("Unexpected tokens after ." + dt.name(), rest.getFirst());
        }
    }

    private void parseDirective(final LabelDefinition label, final DirectiveToken dt, final List<Token> rest) {
        switch (dt.name()) {
            case "word", "half", "byte" -> {
                final var values = parseIntList(rest, dt);
                if (values != null) {
                    addData(label, dt, values);
                }
            }
            case "ascii", "asciiz" -> {
                final var str = parseSingleString(rest, dt);
                if (str != null) {
                    addData(label, dt, List.of(str));
                }
            }
            case "space", "align" -> {
                final var value = parseSingleInt(rest, dt);
                if (value != null) {
                    addData(label, dt, List.of(value));
                }
            }
            // The linker has replaced all others
            case "include" -> addError(".include must be at the start of a line, without a label", dt);
            default -> addError("Directive not supported: ." + dt.name(), dt);
        }
    }

    private void addData(final LabelDefinition label, final DirectiveToken dt, final List<Value> values) {
        this.data.add(new ParsedDataDeclaration(this.currentSourceId, dt.pos(), label, dt.name(),
                values.stream().map(Value::value).toList(), values.stream().map(Value::pos).toList()));
    }

    private void parseInstruction(final LabelDefinition label, final InstructionToken it, final List<Token> rest) {
        final var op = it.name();
        final var instr = Instruction.fromMnemonic(op).orElse(null);
        if (instr == null) {
            addError("Unknown instruction: " + op, it);
            return;
        }

        final var operands = switch (instr.format()) {
            case R -> parseOperands(rest, it, OperandKind.REGISTER, OperandKind.REGISTER, OperandKind.REGISTER);
            case I_ARITH ->
                parseOperands(rest, it, OperandKind.REGISTER, OperandKind.REGISTER, OperandKind.IMMEDIATE);
            case LOAD -> parseOperands(rest, it, OperandKind.REGISTER, OperandKind.MEMORY);
            case STORE -> parseOperands(rest, it, OperandKind.MEMORY, OperandKind.REGISTER);
            case RD_IMM -> parseOperands(rest, it, OperandKind.REGISTER, OperandKind.IMMEDIATE);
            case RS_LABEL -> parseOperands(rest, it, OperandKind.REGISTER, OperandKind.LABEL);
            case LABEL -> parseOperands(rest, it, OperandKind.LABEL);
            case RS -> parseOperands(rest, it, OperandKind.REGISTER);
            case IMM -> parseOperands(rest, it, OperandKind.IMMEDIATE);
        };

        if (operands != null) {
            this.code.add(new ParsedInstruction(this.currentSourceId, it.pos(), label, op, operands));
        }
    }

    /// Parses operands that are separated by commas.
    ///
    /// @param tokens    the tokens behind the statement
    /// @param statement the token of the statement, where missing operands are reported
    /// @param kinds     the expected operands
    /// @return the operands, or `null` after an error in one of them
    private List<Operand> parseOperands(final List<Token> tokens, final Token statement, final OperandKind... kinds) {
        final var cursor = new Cursor(tokens, statement);
        final var operands = new ArrayList<Operand>();
        for (final var kind : kinds) {
            if (!operands.isEmpty() && !expectComma(cursor, "','")) {
                return null;
            }
            final var operand = switch (kind) {
                case REGISTER -> expectRegister(cursor);
                case IMMEDIATE -> expectImmediate(cursor);
                case MEMORY -> expectMemory(cursor);
                case LABEL -> expectLabel(cursor);
            };
            if (operand == null) {
                return null;
            }
            operands.add(operand);
        }
        expectEnd(cursor);
        return List.copyOf(operands);
    }

    /// {@return whether there is another token} Otherwise the missing part is reported.
    private boolean expectMore(final Cursor cursor, final String expected) {
        if (!cursor.hasNext()) {
            addErrorWithoutLength("Expected " + expected, cursor.statement);
            return false;
        }
        return true;
    }

    private void addUnexpected(final String expected, final Token token) {
        addError("Expected " + expected + ", got: " + token.raw(), token);
    }

    private Operand expectRegister(final Cursor cursor) {
        if (!expectMore(cursor, "register")) {
            return null;
        }
        final var token = cursor.next();
        if (token instanceof final RegisterToken register) {
            return new RegisterOperand(register.span(), register.number());
        }
        addUnexpected("register", token);
        return null;
    }

    private Operand expectImmediate(final Cursor cursor) {
        if (!expectMore(cursor, "immediate value")) {
            return null;
        }
        return switch (cursor.next()) {
            case final IntLiteralToken number ->
                new ImmediateOperand(number.span(), number.value(), number.isHexadecimal());
            case final LabelReferenceToken label -> new LabelImmediateOperand(label.span(), label.name());
            case final Token other -> {
                addUnexpected("immediate value", other);
                yield null;
            }
        };
    }

    private Operand expectLabel(final Cursor cursor) {
        if (!expectMore(cursor, "label")) {
            return null;
        }
        final var token = cursor.next();
        if (token instanceof final LabelReferenceToken label) {
            return new LabelOperand(label.span(), label.name());
        }
        addUnexpected("label", token);
        return null;
    }

    /// An offset, which is a number or a label, and a register in parentheses.
    private Operand expectMemory(final Cursor cursor) {
        if (!expectMore(cursor, "memory operand")) {
            return null;
        }
        final var offset = cursor.next();
        if (!(offset instanceof IntLiteralToken || offset instanceof LabelReferenceToken)) {
            addUnexpected("memory offset (integer or label)", offset);
            return null;
        }
        final var base = expectBaseRegister(cursor);
        if (base == null) {
            return null;
        }
        return switch (offset) {
            case final IntLiteralToken number ->
                new MemoryOperand(number.span(), number.value(), number.isHexadecimal(), base.number());
            case final LabelReferenceToken label ->
                new LabelMemoryOperand(label.span(), label.name(), base.number());
            default -> throw new IllegalStateException("Unchecked offset: " + offset);
        };
    }

    private RegisterToken expectBaseRegister(final Cursor cursor) {
        if (!cursor.hasNext() || !(cursor.next() instanceof LeftParenToken)) {
            addErrorWithoutLength("Expected '(' after memory offset", cursor.statement);
            return null;
        }
        if (!cursor.hasNext() || !(cursor.next() instanceof final RegisterToken base)) {
            addErrorWithoutLength("Expected base register inside '(...)'", cursor.statement);
            return null;
        }
        if (!cursor.hasNext() || !(cursor.next() instanceof RightParenToken)) {
            addErrorWithoutLength("Expected ')' after base register", cursor.statement);
            return null;
        }
        return base;
    }

    private boolean expectComma(final Cursor cursor, final String expected) {
        if (!expectMore(cursor, expected)) {
            return false;
        }
        final var token = cursor.next();
        if (token instanceof CommaToken) {
            return true;
        }
        addUnexpected(expected, token);
        return false;
    }

    private void expectEnd(final Cursor cursor) {
        if (cursor.hasNext()) {
            final var token = cursor.next();
            addError("Unexpected token: " + token.raw(), token);
        }
    }

    private List<Value> parseIntList(final List<Token> tokens, final Token statement) {
        final var cursor = new Cursor(tokens, statement);
        final var values = new ArrayList<Value>();
        do {
            if (!values.isEmpty() && !expectComma(cursor, "',' or end of line")) {
                return null;
            }
            final var value = expectInt(cursor);
            if (value == null) {
                return null;
            }
            values.add(value);
        } while (cursor.hasNext());
        return List.copyOf(values);
    }

    private Value parseSingleInt(final List<Token> tokens, final Token statement) {
        final var cursor = new Cursor(tokens, statement);
        final var value = expectInt(cursor);
        if (value != null) {
            expectEnd(cursor);
        }
        return value;
    }

    private Value parseSingleString(final List<Token> tokens, final Token statement) {
        final var cursor = new Cursor(tokens, statement);
        if (!expectMore(cursor, "string literal")) {
            return null;
        }
        final var token = cursor.next();
        if (!(token instanceof final StringLiteralToken string)) {
            addUnexpected("string literal", token);
            return null;
        }
        expectEnd(cursor);
        return new Value(string.value(), string.span());
    }

    private Value expectInt(final Cursor cursor) {
        if (!expectMore(cursor, "integer value")) {
            return null;
        }
        final var token = cursor.next();
        if (token instanceof final IntLiteralToken number) {
            return new Value(Integer.valueOf(number.value()), number.span());
        }
        addUnexpected("integer value", token);
        return null;
    }

    private void addError(final String msg, final Token token) {
        addDiagnostic(Diagnostic.Severity.ERROR, this.currentSourceId, msg, token.span());
    }

    /// Reports an error at the position of a token that is not wrong itself.
    private void addErrorWithoutLength(final String msg, final Token token) {
        addDiagnostic(Diagnostic.Severity.ERROR, this.currentSourceId, msg,
                new TextPosition(token.pos().line(), token.pos().column(), 0));
    }

    private void addDiagnostic(final Diagnostic.Severity severity, final UUID sourceId, final String msg,
            final TextPosition pos) {
        this.diagnostics.add(new Diagnostic(Diagnostic.Stage.PARSING, severity, sourceId, pos, msg));
    }

    private enum OperandKind {
        REGISTER, IMMEDIATE, MEMORY, LABEL
    }

    /// A value of a data declaration.
    private record Value(Object value, TextPosition pos) {
    }

    /// Walks through the tokens behind a statement.
    private static final class Cursor {

        private final List<Token> tokens;
        private final Token statement;
        private int pos;

        Cursor(final List<Token> tokens, final Token statement) {
            this.tokens = tokens;
            this.statement = statement;
        }

        boolean hasNext() {
            return this.pos < this.tokens.size();
        }

        Token next() {
            final var token = this.tokens.get(this.pos);
            this.pos++;
            return token;
        }
    }
}
