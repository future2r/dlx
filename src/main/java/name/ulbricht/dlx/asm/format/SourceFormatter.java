package name.ulbricht.dlx.asm.format;

import java.util.ArrayList;
import java.util.List;

import name.ulbricht.dlx.asm.lexer.CommaToken;
import name.ulbricht.dlx.asm.lexer.CommentToken;
import name.ulbricht.dlx.asm.lexer.DirectiveToken;
import name.ulbricht.dlx.asm.lexer.EOLToken;
import name.ulbricht.dlx.asm.lexer.LabelDefinitionToken;
import name.ulbricht.dlx.asm.lexer.LeftParenToken;
import name.ulbricht.dlx.asm.lexer.Lexer;
import name.ulbricht.dlx.asm.lexer.LexerMode;
import name.ulbricht.dlx.asm.lexer.RightParenToken;
import name.ulbricht.dlx.asm.lexer.Token;
import name.ulbricht.dlx.asm.lexer.UnknownToken;
import name.ulbricht.dlx.asm.lexer.WhitespaceToken;

/// Arranges labels, instructions, operands and comments in columns.
///
/// Only spaces and tabs between the tokens change, so the program and the number of its lines stay
/// the same. It works on the tokens, because the parsed program has neither the comments nor the
/// lines with errors.
public final class SourceFormatter {

    private static final int STATEMENT_COLUMN = 8;
    private static final int OPERAND_COLUMN = 16;
    private static final int COMMENT_COLUMN = 34;

    private final Lexer lexer = new Lexer(LexerMode.HIGHLIGHTING);

    // The column of the comment behind the code of the line before, there and in the result, or -1
    private int oldCommentColumn = -1;
    private int newCommentColumn = -1;

    /// Creates a new formatter.
    public SourceFormatter() {
    }

    /// Formats the lines of a source. A line with something that no token begins with stays as it is.
    ///
    /// @param lines the lines without their separators
    /// @return the same number of formatted lines
    public List<String> format(final List<String> lines) {
        this.oldCommentColumn = -1;
        return lines.stream().map(this::formatLine).toList();
    }

    private String formatLine(final String line) {
        final var code = new ArrayList<Token>();
        CommentToken comment = null;
        for (final var token : this.lexer.tokenizeLine(line, 0)) {
            switch (token) {
                case UnknownToken _ -> {
                    this.oldCommentColumn = -1;
                    return line;
                }
                case final CommentToken found -> comment = found;
                case WhitespaceToken _, EOLToken _ -> { }
                default -> code.add(token);
            }
        }

        if (code.isEmpty() && comment != null) {
            return " ".repeat(commentLineColumn(comment.pos().column())) + comment.raw().stripTrailing();
        }

        final var result = formatCode(code);
        this.oldCommentColumn = -1;
        if (comment != null) {
            pad(result, COMMENT_COLUMN);
            this.oldCommentColumn = comment.pos().column();
            this.newCommentColumn = result.length();
            result.append(comment.raw().stripTrailing());
        }
        return result.toString();
    }

    /// {@return the column of a comment without code: it stays at the start of the line or below the
    /// comment that it continues, and otherwise belongs to the statements}
    private int commentLineColumn(final int column) {
        if (column == this.oldCommentColumn) {
            return this.newCommentColumn;
        }
        this.oldCommentColumn = -1;
        return column == 0 ? 0 : STATEMENT_COLUMN;
    }

    private static StringBuilder formatCode(final List<Token> code) {
        final var result = new StringBuilder();
        var rest = code;
        if (!rest.isEmpty() && rest.getFirst() instanceof final LabelDefinitionToken label) {
            result.append(label.raw());
            rest = rest.subList(1, rest.size());
        }
        if (rest.isEmpty()) {
            return result;
        }

        var previous = rest.getFirst();
        pad(result, STATEMENT_COLUMN).append(previous.raw());
        // The values of a directive follow it directly, because the names differ too much in length
        final var operands = rest.subList(1, rest.size());
        if (!operands.isEmpty()) {
            pad(result, previous instanceof DirectiveToken ? 0 : OPERAND_COLUMN);
        }
        for (final var token : operands) {
            if (token != operands.getFirst() && isSeparated(previous, token)) {
                result.append(' ');
            }
            result.append(token.raw());
            previous = token;
        }
        return result;
    }

    private static boolean isSeparated(final Token previous, final Token token) {
        return !(token instanceof CommaToken || token instanceof RightParenToken
                || previous instanceof LeftParenToken
                || token instanceof LeftParenToken && !(previous instanceof CommaToken));
    }

    /// Fills the line with spaces up to a column, but with at least one behind existing text.
    private static StringBuilder pad(final StringBuilder line, final int column) {
        final var minimum = line.isEmpty() ? 0 : 1;
        return line.repeat(' ', Math.max(minimum, column - line.length()));
    }
}
