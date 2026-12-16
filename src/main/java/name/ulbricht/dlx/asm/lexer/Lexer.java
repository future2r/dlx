package name.ulbricht.dlx.asm.lexer;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.Directive;
import name.ulbricht.dlx.asm.Instruction;
import name.ulbricht.dlx.util.TextPosition;

/// The lexer for the DLX assembler.
public final class Lexer {

    private static final System.Logger LOG = System.getLogger(Lexer.class.getName());

    /// Sentinel used to stamp diagnostics emitted by [#tokenizeLine] callers
    /// that have no source identity (e.g. the syntax highlighter, which
    /// discards diagnostics). Real assembler-mode runs override this in
    /// [#tokenize].
    private static final UUID NO_SOURCE = new UUID(0L, 0L);

    private final LexerMode mode;
    private final List<Token> tokens = new ArrayList<>();
    private final List<Diagnostic> diagnostics = new ArrayList<>();

    private UUID sourceId = NO_SOURCE; // id of the source unit being lexed
    private String src; // current line text
    private int line; // 0-based line index
    private int pos; // current character position in src

    /// Creates a new Lexer with the given mode.
    ///
    /// @param mode Determines which tokens are emitted and which are skipped.
    public Lexer(final LexerMode mode) {
        this.mode = requireNonNull(mode);
    }

    /// Tokenises one source line.
    ///
    /// @param source     The line text.
    /// @param lineNumber 0-based line index (used as [TextPosition#line]).
    /// @return List of tokens found in the line. In [LexerMode#ASSEMBLER] mode, this
    ///         will exclude whitespace and comments.
    public List<Token> tokenizeLine(final String source, final int lineNumber) {
        this.src = requireNonNull(source);
        this.line = lineNumber;
        this.pos = 0;
        this.tokens.clear();
        this.diagnostics.clear();

        scanLine();
        return List.copyOf(this.tokens);
    }

    /// Tokenizes an entire source file split into lines.
    ///
    /// Diagnostics from all lines are accumulated and returned in
    /// [TokenizedProgram#diagnostics()].
    ///
    /// @param id    Unique identifier for the tokenized program.
    /// @param lines The source lines.
    /// @return [TokenizedProgram] containing the flat token list and any
    ///         diagnostics. In [LexerMode#ASSEMBLER] mode, whitespace and comments
    ///         are excluded from the token list.
    public TokenizedProgram tokenize(final UUID id, final String lines) {
        requireNonNull(id);
        requireNonNull(lines);

        LOG.log(System.Logger.Level.DEBUG, "Starting lexing of program " + id + ".");

        this.sourceId = id;

        final var allTokens = new ArrayList<Token>();
        final var allDiagnostics = new ArrayList<Diagnostic>();
        final var lineArray = lines.split("\\R", -1);
        for (var i = 0; i < lineArray.length; i++) {
            allTokens.addAll(tokenizeLine(lineArray[i], i));
            allDiagnostics.addAll(this.diagnostics); // collect before next call clears them
        }

        final var errorCount = allDiagnostics.stream()
                .filter(d -> d.severity() == Diagnostic.Severity.ERROR).count();
        if (errorCount == 0) {
            LOG.log(System.Logger.Level.DEBUG, "Lexing of program " + id + " completed successfully.");
        } else {
            LOG.log(System.Logger.Level.DEBUG,
                    "Lexing of program " + id + " completed with " + errorCount + " error(s).");
        }

        return new TokenizedProgram(id, allTokens, allDiagnostics);
    }

    private void scanLine() {
        while (this.pos < this.src.length()) {
            scanToken();
        }

        // End of line marker — always emitted in both modes
        emit(new EOLToken(new TextPosition(this.line, this.pos)));
    }

    private void scanToken() {
        final var start = this.pos;
        final var c = this.src.charAt(this.pos);

        if (scanStructuralToken(start, c) || scanLiteralToken(start, c)) {
            return;
        }

        // Unrecognised character
        addError("Unexpected character '" + c + "'", start, 1);
        emit(new UnknownToken(new TextPosition(this.line, start), String.valueOf(c)));
        this.pos++;
    }

    private boolean scanStructuralToken(final int start, final char c) {
        if (isWhitespace(c)) {
            scanWhitespace(start);
            return true;
        }

        return switch (c) {
            case ';' -> {
                scanComment(start);
                yield true;
            }
            case ',' -> {
                scanComma();
                yield true;
            }
            case '(' -> {
                scanLParen();
                yield true;
            }
            case ')' -> {
                scanRParen();
                yield true;
            }
            default -> false;
        };
    }

    private boolean scanLiteralToken(final int start, final char c) {
        if (c == '"') {
            scanString(start);
            return true;
        }
        if (c == '.') {
            scanDirective(start);
            return true;
        }
        if (isSign(c) && hasDigitAhead(this.pos + 1)) {
            scanNumber(start);
            return true;
        }
        if (Character.isDigit(c)) {
            scanNumber(start);
            return true;
        }
        if (Character.isLetter(c) || c == '_') {
            scanWord(start);
            return true;
        }
        return false;
    }

    private void scanWhitespace(final int start) {
        while (this.pos < this.src.length() && isWhitespace(this.src.charAt(this.pos))) {
            this.pos++;
        }
        if (this.mode == LexerMode.HIGHLIGHTING) {
            emit(new WhitespaceToken(new TextPosition(this.line, start), this.src.substring(start, this.pos)));
        }
        // ASSEMBLER mode: silently skip
    }

    private void scanComment(final int start) {
        // Consume from ';' to end of line
        this.pos = this.src.length();
        final var raw = this.src.substring(start);
        if (this.mode == LexerMode.HIGHLIGHTING) {
            emit(new CommentToken(new TextPosition(this.line, start), raw));
        }
        // ASSEMBLER mode: silently skip
    }

    private void scanComma() {
        final var start = this.pos++;
        emit(new CommaToken(new TextPosition(this.line, start)));
    }

    private void scanLParen() {
        final var start = this.pos++;
        emit(new LeftParenToken(new TextPosition(this.line, start)));
    }

    private void scanRParen() {
        final var start = this.pos++;
        emit(new RightParenToken(new TextPosition(this.line, start)));
    }

    private void scanDirective(final int start) {
        this.pos++; // consume '.'
        while (this.pos < this.src.length() && isIdentChar(this.src.charAt(this.pos))) {
            this.pos++;
        }
        final var raw = this.src.substring(start, this.pos);
        final var name = raw.substring(1).toLowerCase(Locale.ROOT); // strip dot, normalise

        if (Directive.isKnown(name)) {
            emit(new DirectiveToken(new TextPosition(this.line, start), raw, name));
        } else {
            addError("Unknown directive '" + raw + "'", start, raw.length());
            emit(new UnknownToken(new TextPosition(this.line, start), raw));
        }
    }

    private void scanNumber(final int start) {
        // Consume optional sign
        if (this.pos < this.src.length() && isSign(this.src.charAt(this.pos))) {
            this.pos++;
        }

        var hex = false;
        if (this.pos + 1 < this.src.length()
                && this.src.charAt(this.pos) == '0'
                && Character.toLowerCase(this.src.charAt(this.pos + 1)) == 'x') {
            hex = true;
            this.pos += 2;
            while (this.pos < this.src.length() && isHexDigit(this.src.charAt(this.pos))) {
                this.pos++;
            }
        } else {
            while (this.pos < this.src.length() && Character.isDigit(this.src.charAt(this.pos))) {
                this.pos++;
            }
        }

        final var raw = this.src.substring(start, this.pos);

        try {
            final var value = hex ? parseHex(raw) : Integer.parseInt(raw);
            emit(new IntLiteralToken(new TextPosition(this.line, start), raw, value));
        } catch (NumberFormatException _) {
            addError("Invalid number '" + raw + "'", start, raw.length());
            emit(new UnknownToken(new TextPosition(this.line, start), raw));
        }
    }

    /// Parses a hexadecimal literal with an optional sign. Without a minus sign
    /// the full unsigned 32-bit range is valid, so `0xFFFFFFFF` is -1.
    private static int parseHex(final String raw) {
        final var digits = raw.substring(raw.indexOf('0') + 2); // strip sign and 0x
        return raw.startsWith("-")
                ? Integer.parseInt("-" + digits, 16)
                : Integer.parseUnsignedInt(digits, 16);
    }

    private void scanString(final int start) {
        this.pos++; // consume opening '"'
        final var value = new StringBuilder();
        var closed = false;

        while (this.pos < this.src.length()) {
            final var c = this.src.charAt(this.pos++);
            if (c == '"') {
                closed = true;
                break;
            }
            if (c == '\\') {
                if (this.pos >= this.src.length()) {
                    break;
                }
                final var esc = this.src.charAt(this.pos++);
                value.append(switch (esc) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    case 'r' -> '\r';
                    case '\\' -> '\\';
                    case '"' -> '"';
                    case '0' -> '\0';
                    default -> {
                        addError("Unknown escape '\\" + esc + "'", this.pos - 2, 2);
                        yield esc;
                    }
                });
            } else {
                value.append(c);
            }
        }

        final var raw = this.src.substring(start, this.pos);
        if (!closed) {
            addError("Unterminated string literal", start, raw.length());
        }

        emit(new StringLiteralToken(new TextPosition(this.line, start), raw, value.toString()));
    }

    private void scanWord(final int start) {
        while (this.pos < this.src.length() && isIdentChar(this.src.charAt(this.pos))) {
            this.pos++;
        }

        final var raw = this.src.substring(start, this.pos);
        final var lower = raw.toLowerCase(Locale.ROOT);
        final var isLabel = this.pos < this.src.length() && this.src.charAt(this.pos) == ':';

        if (isLabel) {
            this.pos++; // consume ':'
            final var rawWithColon = this.src.substring(start, this.pos);
            emit(new LabelDefinitionToken(new TextPosition(this.line, start), rawWithColon, lower));
            if (registerNumber(lower) >= 0 || Instruction.isKnown(lower)) {
                addDiagnostic(Diagnostic.Severity.WARNING, "Label '" + raw
                        + "' cannot be used: it has the name of a register or an instruction", start, raw.length());
            }
            return;
        }

        // Register? r0..r31
        final var register = registerNumber(lower);
        if (register >= 0) {
            emit(new RegisterToken(new TextPosition(this.line, start), raw, register));
            return;
        }

        // Instruction?
        if (Instruction.isKnown(lower)) {
            emit(new InstructionToken(new TextPosition(this.line, start), raw, lower));
            return;
        }

        // Otherwise: label reference (branch target, data symbol)
        emit(new LabelReferenceToken(new TextPosition(this.line, start), raw, lower));
    }

    /// {@return the number of the register with the given lowercase name, or -1 if there is
    /// none}
    private static int registerNumber(final String name) {
        if (name.length() < 2 || name.charAt(0) != 'r' || !isAllDigits(name, 1)) {
            return -1;
        }
        try {
            final var number = Integer.parseInt(name.substring(1));
            return number <= 31 ? number : -1;
        } catch (NumberFormatException _) {
            return -1; // more digits than an integer has
        }
    }

    private void emit(final Token t) {
        this.tokens.add(t);
    }

    private void addError(final String msg, final int col, final int length) {
        addDiagnostic(Diagnostic.Severity.ERROR, msg, col, length);
    }

    private void addDiagnostic(final Diagnostic.Severity severity, final String msg, final int col,
            final int length) {
        this.diagnostics.add(new Diagnostic(Diagnostic.Stage.LEXING, severity, this.sourceId,
                new TextPosition(this.line, col, length), msg));
    }

    private static boolean isWhitespace(final char c) {
        return c == ' ' || c == '\t';
    }

    private static boolean isSign(final char c) {
        return c == '-' || c == '+';
    }

    private static boolean isHexDigit(final char c) {
        return Character.isDigit(c)
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');
    }

    private static boolean isIdentChar(final char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static boolean isAllDigits(final String s, final int from) {
        if (from >= s.length()) {
            return false;
        }
        for (var i = from; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /// Returns `true` if `src[pos]` looks like the start of a digit sequence.
    private boolean hasDigitAhead(final int p) {
        return p < this.src.length() && Character.isDigit(this.src.charAt(p));
    }
}
