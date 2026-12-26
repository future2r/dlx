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
            default -> addError("Unexpected token", token, token.raw().length());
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
            addError("Unexpected tokens after ." + dt.name(), rest.getFirst(), 0);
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
            case "include" -> addError(".include must be at the start of a line, without a label", dt,
                    dt.raw().length());
            default -> addError("Directive not supported: ." + dt.name(), dt, dt.raw().length());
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
            addError("Unknown instruction: " + op, it, it.raw().length());
            return;
        }

        final var operands = switch (instr.format()) {
            case R -> parseRdRs1Rs2(rest, it);
            case I_ARITH -> parseRdRs1Imm(rest, it);
            case LOAD -> parseRdMem(rest, it);
            case STORE -> parseRsrcMem(rest, it);
            case RD_IMM -> parseRdImm(rest, it);
            case RS_LABEL -> parseRsLabel(rest, it);
            case LABEL -> parseLabel(rest, it);
            case RS -> parseRs(rest, it);
            case IMM -> parseImm(rest, it);
        };

        if (operands != null) {
            this.code.add(new ParsedInstruction(this.currentSourceId, it.pos(), label, op, operands));
        }
    }

    /// Rd, Rs1, Rs2
    private List<Operand> parseRdRs1Rs2(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var rd = expectRegister(cursor, ctx);
        if (rd == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var rs1 = expectRegister(cursor, ctx);
        if (rs1 == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var rs2 = expectRegister(cursor, ctx);
        if (rs2 == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(rd, rs1, rs2);
    }

    /// Rd, Rs1, Imm
    private List<Operand> parseRdRs1Imm(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var rd = expectRegister(cursor, ctx);
        if (rd == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var rs1 = expectRegister(cursor, ctx);
        if (rs1 == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var imm = expectImmediate(cursor, ctx);
        if (imm == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(rd, rs1, imm);
    }

    /// Rd, mem(Rs)
    private List<Operand> parseRdMem(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var rd = expectRegister(cursor, ctx);
        if (rd == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var mem = expectMemory(cursor, ctx);
        if (mem == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(rd, mem);
    }

    /// mem(Rs), Rsrc
    private List<Operand> parseRsrcMem(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var mem = expectMemory(cursor, ctx);
        if (mem == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var rsrc = expectRegister(cursor, ctx);
        if (rsrc == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(mem, rsrc);
    }

    /// Rd, Imm
    private List<Operand> parseRdImm(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var rd = expectRegister(cursor, ctx);
        if (rd == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var imm = expectImmediate(cursor, ctx);
        if (imm == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(rd, imm);
    }

    /// Rs, Label
    private List<Operand> parseRsLabel(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var rs = expectRegister(cursor, ctx);
        if (rs == null) {
            return null;
        }
        if (!expectComma(cursor, ctx)) {
            return null;
        }
        final var lbl = expectLabelRef(cursor, ctx);
        if (lbl == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(rs, lbl);
    }

    /// Label
    private List<Operand> parseLabel(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var lbl = expectLabelRef(cursor, ctx);
        if (lbl == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(lbl);
    }

    /// Rs
    private List<Operand> parseRs(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var rs = expectRegister(cursor, ctx);
        if (rs == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(rs);
    }

    /// Imm
    private List<Operand> parseImm(final List<Token> tokens, final Token ctx) {
        final var cursor = new Cursor(tokens);
        final var imm = expectImmediate(cursor, ctx);
        if (imm == null) {
            return null;
        }
        expectEnd(cursor);
        return List.of(imm);
    }

    private RegisterOperand expectRegister(final Cursor cursor, final Token ctx) {
        if (!cursor.hasNext()) {
            addError("Expected register", ctx, 0);
            return null;
        }
        final var token = cursor.peek();
        if (token instanceof final RegisterToken rt) {
            cursor.advance();
            return new RegisterOperand(rt.span(), rt.number());
        }
        addError("Expected register, got: " + token.raw(), token, token.raw().length());
        return null;
    }

    private Operand expectImmediate(final Cursor cursor, final Token ctx) {
        if (!cursor.hasNext()) {
            addError("Expected immediate value", ctx, 0);
            return null;
        }
        final var token = cursor.peek();
        if (token instanceof final IntLiteralToken il) {
            cursor.advance();
            return new ImmediateOperand(il.span(), il.value(), il.isHexadecimal());
        }
        if (token instanceof final LabelReferenceToken lrt) {
            cursor.advance();
            return new LabelImmediateOperand(lrt.span(), lrt.name());
        }
        addError("Expected immediate value, got: " + token.raw(), token, token.raw().length());
        return null;
    }

    private LabelOperand expectLabelRef(final Cursor cursor, final Token ctx) {
        if (!cursor.hasNext()) {
            addError("Expected label", ctx, 0);
            return null;
        }
        final var token = cursor.peek();
        if (token instanceof final LabelReferenceToken lrt) {
            cursor.advance();
            return new LabelOperand(lrt.span(), lrt.name());
        }
        addError("Expected label, got: " + token.raw(), token, token.raw().length());
        return null;
    }

    private Operand expectMemory(final Cursor cursor, final Token ctx) {
        if (!cursor.hasNext()) {
            addError("Expected memory operand", ctx, 0);
            return null;
        }
        final var offsetToken = cursor.peek();

        switch (offsetToken) {
            case final IntLiteralToken ilt -> {
                cursor.advance();
                return parseMemoryWithBase(cursor, ilt, null, ctx);
            }
            case final LabelReferenceToken lrt -> {
                cursor.advance();
                return parseMemoryWithBase(cursor, null, lrt, ctx);
            }
            default -> {
                addError("Expected memory offset (integer or label), got: " + offsetToken.raw(),
                        offsetToken, offsetToken.raw().length());
                return null;
            }
        }
    }

    private Operand parseMemoryWithBase(
            final Cursor cursor,
            final IntLiteralToken intOffset,
            final LabelReferenceToken labelOffset,
            final Token ctx) {

        if (!cursor.hasNext() || !(cursor.peek() instanceof LeftParenToken)) {
            addError("Expected '(' after memory offset", ctx, 0);
            return null;
        }
        cursor.advance(); // consume '('

        final var baseToken = cursor.hasNext() ? cursor.peek() : null;
        if (!(baseToken instanceof final RegisterToken registerToken)) {
            addError("Expected base register inside '(...)'", ctx, 0);
            return null;
        }
        final var baseReg = registerToken.number();
        cursor.advance(); // consume register

        if (!cursor.hasNext() || !(cursor.peek() instanceof RightParenToken)) {
            addError("Expected ')' after base register", ctx, 0);
            return null;
        }
        cursor.advance(); // consume ')'

        return labelOffset != null
                ? new LabelMemoryOperand(labelOffset.span(), labelOffset.name(), baseReg)
                : new MemoryOperand(intOffset.span(), intOffset.value(), intOffset.isHexadecimal(), baseReg);
    }

    private boolean expectComma(final Cursor cursor, final Token ctx) {
        if (!cursor.hasNext()) {
            addError("Expected ','", ctx, 0);
            return false;
        }
        final var token = cursor.peek();
        if (token instanceof CommaToken) {
            cursor.advance();
            return true;
        }
        addError("Expected ',', got: " + token.raw(), token, token.raw().length());
        return false;
    }

    private void expectEnd(final Cursor cursor) {
        if (cursor.hasNext()) {
            final var token = cursor.peek();
            addError("Unexpected token: " + token.raw(), token, token.raw().length());
        }
    }

    private List<Value> parseIntList(final List<Token> tokens, final Token ctx) {
        if (tokens.isEmpty()) {
            addError("Expected integer value", ctx, 0);
            return null;
        }
        final var values = new ArrayList<Value>();
        final var cursor = new Cursor(tokens);

        final var first = expectIntLiteral(cursor, ctx);
        if (first == null) {
            return null;
        }
        values.add(first);

        while (cursor.hasNext()) {
            if (!(cursor.peek() instanceof CommaToken)) {
                addError("Expected ',' or end of line, got: " + cursor.peek().raw(),
                        cursor.peek(), cursor.peek().raw().length());
                return null;
            }
            cursor.advance(); // consume comma
            final var next = expectIntLiteral(cursor, ctx);
            if (next == null) {
                return null;
            }
            values.add(next);
        }
        return List.copyOf(values);
    }

    private Value parseSingleInt(final List<Token> tokens, final Token ctx) {
        if (tokens.isEmpty()) {
            addError("Expected integer value", ctx, 0);
            return null;
        }
        final var cursor = new Cursor(tokens);
        final var value = expectIntLiteral(cursor, ctx);
        if (value == null) {
            return null;
        }
        expectEnd(cursor);
        return value;
    }

    private Value parseSingleString(final List<Token> tokens, final Token ctx) {
        if (tokens.isEmpty()) {
            addError("Expected string literal", ctx, 0);
            return null;
        }
        final var cursor = new Cursor(tokens);
        final var token = cursor.peek();
        if (!(token instanceof final StringLiteralToken slt)) {
            addError("Expected string literal, got: " + token.raw(), token, token.raw().length());
            return null;
        }
        cursor.advance();
        expectEnd(cursor);
        return new Value(slt.value(), slt.span());
    }

    private Value expectIntLiteral(final Cursor cursor, final Token ctx) {
        if (!cursor.hasNext()) {
            addError("Expected integer value", ctx, 0);
            return null;
        }
        final var token = cursor.peek();
        if (token instanceof final IntLiteralToken ilt) {
            cursor.advance();
            return new Value(Integer.valueOf(ilt.value()), ilt.span());
        }
        addError("Expected integer value, got: " + token.raw(), token, token.raw().length());
        return null;
    }

    private void addError(final String msg, final Token token, final int len) {
        addDiagnostic(Diagnostic.Severity.ERROR, this.currentSourceId, msg,
                new TextPosition(token.pos().line(), token.pos().column(), len));
    }

    private void addDiagnostic(final Diagnostic.Severity severity, final UUID sourceId, final String msg,
            final TextPosition pos) {
        this.diagnostics.add(new Diagnostic(Diagnostic.Stage.PARSING, severity, sourceId, pos, msg));
    }

    /// A value of a data declaration.
    private record Value(Object value, TextPosition pos) {
    }

    private static final class Cursor {
        private final List<Token> tokens;
        private int pos;

        Cursor(final List<Token> tokens) {
            this.tokens = tokens;
            this.pos = 0;
        }

        boolean hasNext() {
            return this.pos < this.tokens.size();
        }

        Token peek() {
            return this.tokens.get(this.pos);
        }

        void advance() {
            this.pos++;
        }
    }
}
