package name.ulbricht.dlx.ui.view.reference;

import java.util.List;

import name.ulbricht.dlx.asm.Directive;

/// Groups [Directive] constants into logical categories for the reference view.
public enum DirectiveCategory {

    /// Preprocessor directives, handled by the linker stage before parsing.
    PREPROCESSOR(List.of(Directive.INCLUDE)),

    /// Segment control directives.
    SEGMENTS(List.of(Directive.DATA, Directive.TEXT)),

    /// Data declaration directives.
    DATA_DECLARATIONS(List.of(
            Directive.WORD, Directive.HALF, Directive.BYTE,
            Directive.ASCII, Directive.ASCIIZ)),

    /// Memory layout directives.
    MEMORY_LAYOUT(List.of(Directive.SPACE, Directive.ALIGN));

    private final List<Directive> directives;

    DirectiveCategory(final List<Directive> directives) {
        this.directives = directives;
    }

    /// {@return the directives belonging to this category}
    public List<Directive> directives() {
        return this.directives;
    }
}
