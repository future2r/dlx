package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.List;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.TreeView;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.event.TextPositionEvent;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.outline.OutlineItem;
import name.ulbricht.dlx.ui.view.outline.OutlineTreeTableRowFactory;
import name.ulbricht.dlx.ui.view.outline.OutlineView;
import name.ulbricht.dlx.ui.view.problems.ProblemItem;
import name.ulbricht.dlx.ui.view.problems.ProblemsView;
import name.ulbricht.dlx.util.TextPosition;

@DisplayName("Included files")
final class IncludedFileTest extends MainWindowTestBase {

    @Test
    @DisplayName("an included file that another program changed updates the program that includes it")
    void includeChangedOnDisk() throws Exception {
        final var main = Files.writeString(dir().resolve("main.s"), ".include \"part.s\"\n");
        final var window = open("part.s", ".text\ntrap 0\n");
        ViewServices.userPreferences().addRecentFile(main);
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> window.recentFile().fire());
        Files.writeString(dir().resolve("part.s"), ".text\ntrap 1\ntrap 0\n");

        FxToolkit.run(() -> {
            assertEquals("main.s", editor(window).getName());
            window.controller().getEditorTabs().checkFiles();
        });
        MainWindow.waitUntil(() -> Boolean.valueOf(
                editor(window).getViewModel().getParsedProgram().code().size() == 2));
    }

    @Test
    @DisplayName("an included file without a tab that another program changed updates the program")
    void unopenedIncludeChangedOnDisk() throws Exception {
        final var part = Files.writeString(dir().resolve("part.s"), ".text\ntrap 0\n");
        final var window = open("main.s", ".include \"part.s\"\n");
        Files.writeString(part, ".text\ntrap 1\ntrap 0\n");

        FxToolkit.run(() -> window.controller().getEditorTabs().checkFiles());

        MainWindow.waitUntil(() -> Boolean.valueOf(
                editor(window).getViewModel().getParsedProgram().code().size() == 2));
    }

    @Test
    @DisplayName("an included file is checked on its own only while no open program includes it")
    void checkedAsPart() throws Exception {
        final var main = Files.writeString(dir().resolve("main.s"), ".include \"part.s\"\n.text\nend: trap 0\n");
        final var window = open("part.s", ".text\nj end\n");
        final var part = FxToolkit.call(() -> editor(window).getViewModel());
        MainWindow.waitUntil(() -> Boolean.valueOf(part.getDiagnostics().size() == 1));

        FxToolkit.run(() -> window.controller().getEditorTabs().open(main));
        MainWindow.waitUntil(() -> Boolean.valueOf(part.getDiagnostics().isEmpty()));
        FxToolkit.run(() -> assertEquals(0, problems(window)));
    }

    @Test
    @DisplayName("a program notices that an included file was renamed, deleted or created")
    void changeInclude() throws Exception {
        final var part = Files.writeString(dir().resolve("part.s"), ".text\ntrap 0\n");
        final var other = dir().resolve("other.s");
        final var window = open("main.s", ".include \"part.s\"\n");

        FxToolkit.call(() -> {
            final var actions = window.controller().getEditorTabs().getFolderActions();
            final var diagnostics = editor(window).getViewModel().getDiagnostics();
            assertTrue(diagnostics.isEmpty());
            actions.rename(part, other);
            assertEquals(1, diagnostics.size());
            actions.rename(other, part);
            assertTrue(diagnostics.isEmpty());
            actions.delete(part);
            assertEquals(1, diagnostics.size());
            actions.createFile(part);
            assertTrue(diagnostics.isEmpty());
            return null;
        });
    }

    @Test
    @DisplayName("a program that was never saved includes files of the open folder, with unsaved changes")
    void includeWithoutFile() throws Exception {
        final var window = open("part.s", ".text\n");
        try {
            edit(window);
            window.fire("main.menu.file.new.text");
            FxToolkit.run(() -> {
                final var program = editor(window).getViewModel();
                type(editor(window), ".include \"part.s\"\n");
                assertEquals(1, program.getDiagnostics().size());

                window.controller().openFolder(dir());
                assertEquals(List.of(), program.getDiagnostics());
                final var part = window.controller().getEditorTabs().getEditors().getFirst();
                type(part, "unknown 1\n");
                assertFalse(program.includedOriginsProperty().getFirst().diagnosticsProperty().isEmpty());
            });

            // A program that is new after a restart uses the folder, too
            final var restarted = open("part.s", ".text\n");
            restarted.fire("main.menu.file.new.text");
            FxToolkit.run(() -> {
                type(editor(restarted), ".include \"part.s\"\n");
                assertEquals(List.of(), editor(restarted).getViewModel().getDiagnostics());
            });
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
    }

    @Test
    @DisplayName("an element of an included file in the outline opens this file")
    void showOutlineOfInclude() throws Exception {
        Files.writeString(dir().resolve("part.s"), ".data\n  msg: .word 1\n");
        final var window = open("main.s", ".include \"part.s\"\n\n\n");

        FxToolkit.run(() -> activateFirstData(window));

        FxToolkit.run(() -> {
            assertEquals("part.s", editor(window).getName());
            assertEquals(1, editor(window).getEditPosition().line());
        });
    }

    @Test
    @DisplayName("a problem in an included file opens this file at the position of the problem")
    void showProblemOfInclude() throws Exception {
        Files.writeString(dir().resolve("part.s"), ".text\n  ?\n");
        final var window = open("main.s", ".include \"part.s\"\n");

        FxToolkit.run(() -> showIncludedPosition(window));

        FxToolkit.run(() -> {
            assertEquals("part.s", editor(window).getName());
            assertEquals(new TextPosition(1, 2), editor(window).getEditPosition());
        });
    }

    @Test
    @DisplayName("the caret stays where it is if the included file cannot be opened")
    void showProblemOfMissingInclude() throws Exception {
        final var part = Files.writeString(dir().resolve("part.s"), ".text\n  ?\n");
        final var window = open("main.s", ".include \"part.s\"\n\n   \n");
        final var position = FxToolkit.call(() -> editor(window).getEditPosition());
        Files.delete(part);
        FxToolkit.run(() -> {
            // Runs while the error message is shown
            Platform.runLater(() -> List.copyOf(Window.getWindows()).forEach(dialog -> ((Stage) dialog).close()));
            showIncludedPosition(window);
        });

        FxToolkit.run(() -> {
            assertEquals("main.s", editor(window).getName());
            assertEquals(position, editor(window).getEditPosition());
        });
    }

    @Test
    @DisplayName("a missing file is created from its problem, with its folder, and opened")
    void createMissingInclude() throws Exception {
        final var window = open("main.s", ".include \"lib/part.s\"\n");

        FxToolkit.call(() -> {
            final var program = editor(window).getViewModel();
            selectProblem(window);
            openMenu(window).fire();

            assertEquals("part.s", editor(window).getName());
            assertEquals("", Files.readString(dir().resolve("lib/part.s")));
            assertEquals(List.of(), program.getDiagnostics());
            assertNull(problemsTree(window).getContextMenu());
            return null;
        });
    }

    @Test
    @DisplayName("the missing file of the clicked problem is created, even if the problems change meanwhile")
    void createClickedInclude() throws Exception {
        final var window = open("main.s", ".include \"a.s\"\n.include \"b.s\"\n");

        FxToolkit.run(() -> {
            problemsTree(window).getSelectionModel().select(2);
            final var item = openMenu(window);
            editor(window).getViewModel().refresh();
            item.fire();

            assertEquals("b.s", editor(window).getName());
            assertTrue(Files.notExists(dir().resolve("a.s")));
        });
    }

    @Test
    @DisplayName("a missing file that was created meanwhile is opened as it is")
    void createExistingInclude() throws Exception {
        final var window = open("main.s", ".include \"part.s\"\n");

        FxToolkit.call(() -> {
            final var program = editor(window).getViewModel();
            selectProblem(window);
            Files.writeString(dir().resolve("part.s"), "trap 0\n");
            openMenu(window).fire();

            assertEquals("part.s", editor(window).getName());
            assertEquals("trap 0\n", Files.readString(dir().resolve("part.s")));
            assertEquals(List.of(), program.getDiagnostics());
            return null;
        });
    }

    @Test
    @DisplayName("a missing file that cannot be created is reported")
    void createMissingIncludeFails() throws Exception {
        Files.writeString(dir().resolve("lib"), "a file, not a folder");
        final var window = open("main.s", ".include \"lib/part.s\"\n");

        FxToolkit.run(() -> {
            selectProblem(window);
            final var item = openMenu(window);
            Platform.runLater(item::fire);
        });

        MainWindow.waitUntil(() -> Boolean.valueOf(closeMessage("problems.createFile.error")));
        FxToolkit.run(() -> assertEquals("main.s", editor(window).getName()));
    }

    @ParameterizedTest
    @ValueSource(strings = { "?", ".include \"part.txt\"", ".include \"/part.s\"" })
    @DisplayName("other problems have no context menu")
    void problemWithoutMissingFile(final String line) throws Exception {
        final var window = open("main.s", line + "\n");

        FxToolkit.run(() -> {
            selectProblem(window);
            assertNull(problemsTree(window).getContextMenu());
        });
    }

    /// Activates the row of the first data element in the outline.
    @SuppressWarnings("unchecked")
    private static void activateFirstData(final MainWindow window) {
        final var outline = view(window, OutlineView.class);
        final var tree = (TreeTableView<OutlineItem>) outline.getRoot().lookup("#structureTreeTableView");
        final var row = new TreeTableRow<OutlineItem>();
        row.updateTreeItem(tree.getRoot().getChildren().getLast().getChildren().getFirst());
        ((OutlineTreeTableRowFactory) tree.getRowFactory()).getOnAction().handle(new ActionEvent(row, row));
    }

    @SuppressWarnings("unchecked")
    private static TreeView<ProblemItem> problemsTree(final MainWindow window) {
        return (TreeView<ProblemItem>) view(window, ProblemsView.class).getRoot().getChildrenUnmodifiable().getFirst();
    }

    private static MenuItem openMenu(final MainWindow window) {
        final var menu = problemsTree(window).getContextMenu();
        menu.getOnShowing().handle(new WindowEvent(menu, WindowEvent.WINDOW_SHOWING));
        return menu.getItems().getFirst();
    }

    private static void selectProblem(final MainWindow window) {
        final var tree = problemsTree(window);
        tree.getSelectionModel().select(tree.getRoot().getChildren().getFirst().getChildren().getFirst());
    }

    private static void showIncludedPosition(final MainWindow window) {
        final var origin = editor(window).getViewModel().includedOriginsProperty().get().getFirst();
        view(window, ProblemsView.class).getOnTextPosition()
                .handle(new TextPositionEvent(new TextPosition(1, 2), origin.id()));
    }
}
