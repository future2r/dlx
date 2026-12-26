package name.ulbricht.dlx.ui.view.editor;

import java.util.ArrayList;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jfx.incubator.scene.control.richtext.SyntaxDecorator;
import jfx.incubator.scene.control.richtext.TextPos;
import jfx.incubator.scene.control.richtext.model.CodeTextModel;
import jfx.incubator.scene.control.richtext.model.RichParagraph;
import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.lexer.CommaToken;
import name.ulbricht.dlx.asm.lexer.CommentToken;
import name.ulbricht.dlx.asm.lexer.DirectiveToken;
import name.ulbricht.dlx.asm.lexer.EOLToken;
import name.ulbricht.dlx.asm.lexer.InstructionToken;
import name.ulbricht.dlx.asm.lexer.IntLiteralToken;
import name.ulbricht.dlx.asm.lexer.LabelDefinitionToken;
import name.ulbricht.dlx.asm.lexer.LabelReferenceToken;
import name.ulbricht.dlx.asm.lexer.LeftParenToken;
import name.ulbricht.dlx.asm.lexer.Lexer;
import name.ulbricht.dlx.asm.lexer.LexerMode;
import name.ulbricht.dlx.asm.lexer.RegisterToken;
import name.ulbricht.dlx.asm.lexer.RightParenToken;
import name.ulbricht.dlx.asm.lexer.StringLiteralToken;
import name.ulbricht.dlx.asm.lexer.Token;
import name.ulbricht.dlx.asm.lexer.UnknownToken;

/// Syntax decorator for the editor's code area. It also underlines the problems.
final class EditorSyntaxDecorator implements SyntaxDecorator {

    /// An underlined part of a line.
    ///
    /// @param start  the first character
    /// @param length the number of characters, at least one
    /// @param style  the name of the style
    record Mark(int start, int length, String style) {
    }

    private Map<Integer, List<Diagnostic>> diagnostics = Map.of();

    /// Changes the problems to underline.
    ///
    /// @param newDiagnostics the problems of the source
    /// @return the lines from the first to the last one that has to be drawn again, or nothing if
    /// the problems are still the same
    Optional<IntSummaryStatistics> setDiagnostics(final List<Diagnostic> newDiagnostics) {
        final var old = this.diagnostics;
        this.diagnostics = newDiagnostics.stream()
                .collect(Collectors.groupingBy(diagnostic -> Integer.valueOf(diagnostic.pos().line())));
        return old.equals(this.diagnostics) ? Optional.empty()
                : Optional.of(Stream.of(old, this.diagnostics).flatMap(lines -> lines.keySet().stream())
                        .mapToInt(Integer::intValue).summaryStatistics());
    }

    /// Finds the parts of a line to underline. A problem without a length belongs to the token at
    /// its position, and one behind the text, where something is missing, to the last character.
    ///
    /// @param index  the index of the line
    /// @param line   the text of the line
    /// @param tokens the tokens of the line
    /// @return the parts to underline
    List<Mark> marks(final int index, final String line, final List<Token> tokens) {
        final var marks = new ArrayList<Mark>();
        for (final var diagnostic : this.diagnostics.getOrDefault(Integer.valueOf(index), List.of())) {
            final var pos = diagnostic.pos();
            final var length = pos.length() > 0 ? pos.length()
                    : tokens.stream().filter(token -> token.pos().column() == pos.column())
                            .mapToInt(token -> token.raw().length()).max().orElse(0);
            var start = pos.column();
            var end = Math.min(start + length, line.length());
            if (start >= end) {
                end = line.stripTrailing().length();
                start = end - 1;
            }
            // An empty line has nothing to underline
            if (start >= 0) {
                marks.add(new Mark(start, end - start,
                        diagnostic.severity() == Diagnostic.Severity.ERROR ? "code-error" : "code-warning"));
            }
        }
        return marks;
    }

    @Override
    public RichParagraph createRichParagraph(final CodeTextModel model, final int index) {
        final var builder = RichParagraph.builder();

        // get the text of the line
        final var line = model.getPlainText(index);

        // Use the lexer in highlighting mode to get the tokens of the line
        final var lexer = new Lexer(LexerMode.HIGHLIGHTING);
        final var tokens = lexer.tokenizeLine(line, index);

        // Handle all the tokens
        for (final var token : tokens) {

            final var style = switch (token) {
                case InstructionToken _ -> "code-instruction";
                case RegisterToken _ -> "code-register";
                case IntLiteralToken _ -> "code-int";
                case StringLiteralToken _ -> "code-string";
                case DirectiveToken _ -> "code-directive";
                case LabelDefinitionToken _ -> "code-label-definition";
                case LabelReferenceToken _ -> "code-label-reference";
                case CommentToken _ -> "code-comment";
                case CommaToken _ -> "code-comma";
                case LeftParenToken _ -> "code-paren";
                case RightParenToken _ -> "code-paren";
                case UnknownToken _ -> "code-unknown";
                case EOLToken _ -> null; // do not add EOL tokens
                default -> "code-default";
            };

            if (style != null) {
                // get the raw text from the token
                final var text = token.raw();

                // Add the text with its style to the builder
                builder.addWithStyleNames(text, style);
            }
        }

        for (final var mark : marks(index, line, tokens)) {
            builder.addWavyUnderline(mark.start(), mark.length(), mark.style());
        }

        // build the rich paragraph
        return builder.build();
    }

    @Override
    public void handleChange(final CodeTextModel model, final TextPos start, final TextPos end, final int charsTop,
            final int linesAdded, final int charsBottom) {
        // nothing to do, the syntax can be determined based on a single line
    }
}
