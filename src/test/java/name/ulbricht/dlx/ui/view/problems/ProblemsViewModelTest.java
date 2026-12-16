package name.ulbricht.dlx.ui.view.problems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.ui.view.editor.EditorViewModel;

@DisplayName("Problems view model")
final class ProblemsViewModelTest {

    private static final String MAIN = ".include \"part.s\"\n.text\ntrap 0\n";

    @TempDir
    private Path dir;
    private ProblemsViewModel viewModel;

    @BeforeEach
    void setUp() {
        this.viewModel = new ProblemsViewModel();
    }

    @Test
    @DisplayName("a source is shown as long as it has problems")
    void problemsComeAndGo() throws IOException {
        final var editor = editor("part.s", "?");
        this.viewModel.addSource(editor);
        assertEquals(List.of("part.s (2)"), groups());
        assertEquals(2, this.viewModel.getTotalProblemsCount());

        editor.sourceProperty().set("");
        assertEquals(List.of(), groups());
        assertEquals(0, this.viewModel.getTotalProblemsCount());

        editor.sourceProperty().set("?");
        this.viewModel.removeSource(editor);
        assertEquals(List.of(), groups());
        assertEquals(0, this.viewModel.getTotalProblemsCount());
    }

    @Test
    @DisplayName("a compile error in an included file is shown although the file is open itself")
    void compileErrorOfOpenInclude() throws IOException {
        final var part = editor("part.s", ".text\nj nowhere\n");
        final var main = editor("main.s", MAIN);
        this.viewModel.addSource(part);
        this.viewModel.addSource(main);
        assertFalse(main.compile());

        main.includedOriginsProperty().get().forEach(this.viewModel::addSource);

        assertEquals(List.of("part.s (1)"), groups());
        final var problem = this.viewModel.getRoot().getChildren().getFirst().getChildren().getFirst().getValue();
        assertEquals("Undefined label 'nowhere'", ((DiagnosticItem) problem).message());
    }

    @Test
    @DisplayName("problems found by several programs are shown once")
    void equalProblemsAreMerged() throws IOException {
        final var part = editor("part.s", "?");
        final var main = editor("main.s", MAIN);
        final var other = editor("other.s", MAIN);
        List.of(part, main, other).forEach(this.viewModel::addSource);
        main.includedOriginsProperty().get().forEach(this.viewModel::addSource);
        other.includedOriginsProperty().get().forEach(this.viewModel::addSource);

        assertEquals(List.of("part.s (2)"), groups());

        this.viewModel.removeSource(part);
        assertEquals(List.of("part.s (2)"), groups());
    }

    @Test
    @DisplayName("after disposal nothing is shown and changes are ignored")
    void dispose() throws IOException {
        final var editor = editor("part.s", "?");
        this.viewModel.addSource(editor);

        this.viewModel.dispose();
        editor.sourceProperty().set("? ?");

        assertEquals(List.of(), groups());
        assertEquals(0, this.viewModel.getTotalProblemsCount());
    }

    private List<String> groups() {
        return this.viewModel.getRoot().getChildren().stream()
                .map(item -> (SourceOriginItem) item.getValue())
                .map(group -> group.sourceOrigin().getName() + " (" + group.diagnosticCount() + ")")
                .toList();
    }

    private EditorViewModel editor(final String fileName, final String source) throws IOException {
        final var editor = new EditorViewModel();
        editor.sourceProperty().set(source);
        editor.saveFile(this.dir.resolve(fileName));
        return editor;
    }
}
