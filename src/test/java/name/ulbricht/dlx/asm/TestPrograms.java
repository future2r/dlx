package name.ulbricht.dlx.asm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import name.ulbricht.dlx.asm.compiler.CompiledProgram;
import name.ulbricht.dlx.asm.compiler.Compiler;
import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.asm.linker.Linker;
import name.ulbricht.dlx.asm.parser.ParsedProgram;
import name.ulbricht.dlx.asm.parser.Parser;
import name.ulbricht.dlx.io.SourceFile;

/// Compiles programs for tests.
public final class TestPrograms {

    private static final Path EXAMPLES = Path.of("assets/examples");

    /// Compiles a source text and expects it to be free of errors.
    ///
    /// @param source the source text
    /// @return the compiled program
    public static CompiledProgram compile(final String source) {
        final var parsed = parse(source);
        final var errors = parsed.diagnostics().stream()
                .filter(diagnostic -> diagnostic.severity() == Diagnostic.Severity.ERROR)
                .toList();
        assertEquals(List.of(), errors);
        final var compiled = new Compiler().compile(parsed);
        assertFalse(compiled.hasErrors(), () -> "Expected no errors but got: " + compiled.diagnostics());
        return compiled;
    }

    /// Compiles a source text that may contain errors for the compiler.
    ///
    /// @param source the source text
    /// @return the compiled program
    public static CompiledProgram compileWithErrors(final String source) {
        return new Compiler().compile(parse(source));
    }

    private static ParsedProgram parse(final String source) {
        return new Parser().parse(new Linker().link(UUID.randomUUID(), null, source, BufferProvider.NONE));
    }

    /// Compiles an example program with its includes and expects no diagnostics at
    /// all.
    ///
    /// @param fileName the name of the file in `assets/examples`
    /// @return the compiled program
    /// @throws IOException if the file cannot be read
    public static CompiledProgram compileExample(final String fileName) throws IOException {
        final var file = EXAMPLES.resolve(fileName);
        final var linked = new Linker().link(UUID.randomUUID(), file, SourceFile.read(file), BufferProvider.NONE);
        assertEquals(List.of(), linked.diagnostics());
        final var parsed = new Parser().parse(linked);
        assertEquals(List.of(), parsed.diagnostics());
        final var compiled = new Compiler().compile(parsed);
        assertEquals(List.of(), compiled.diagnostics());
        return compiled;
    }

    private TestPrograms() {
    }
}
