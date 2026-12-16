package name.ulbricht.dlx.ui.view.outline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.TreeTableView;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;

@SuppressWarnings("static-method")
@DisplayName("Outline view")
final class OutlineViewTest {

    @Test
    @DisplayName("shows the program of the active editor until it is disposed")
    void followsActiveEditor() throws Exception {
        FxToolkit.run(() -> {
            final var editor = EditorView.load(BufferProvider.NONE);
            editor.getViewModel().sourceProperty().set(".text\ntrap 1\ntrap 0");
            final var activeEditor = new SimpleObjectProperty<EditorView>();
            final var view = OutlineView.load(activeEditor);
            assertEquals(0, instructionCount(view));

            activeEditor.set(editor);
            assertEquals(2, instructionCount(view));

            view.dispose();
            assertEquals(0, instructionCount(view));
            activeEditor.set(null);
            activeEditor.set(editor);
            assertEquals(0, instructionCount(view));
        });
    }

    @Test
    @DisplayName("a string is shown as it is written in the source code")
    void escapedString() {
        final var literal = "\"a\\\\b\\\"c\\n\\t\\r\\0\"";
        final var editor = new EditorViewModel();
        editor.sourceProperty().set(".data\ntext: .asciiz " + literal);

        assertEquals(literal, OutlineItem.data(editor.getParsedProgram().data().getFirst()).getOperands());
    }

    private static int instructionCount(final OutlineView view) {
        final var tree = (TreeTableView<?>) view.getRoot().lookup("#structureTreeTableView");
        return tree.getRoot().getChildren().getFirst().getChildren().size();
    }
}
