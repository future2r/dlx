package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeTableRow;
import javafx.scene.control.TreeTableView;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.PickResult;
import javafx.scene.input.ScrollEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import name.ulbricht.dlx.asm.lexer.Lexer;
import name.ulbricht.dlx.asm.linker.Linker;
import name.ulbricht.dlx.asm.parser.Parser;
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.config.ProcessorSpeed;
import name.ulbricht.dlx.config.Session;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.event.TextPositionEvent;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.folder.FolderView;
import name.ulbricht.dlx.ui.view.outline.OutlineItem;
import name.ulbricht.dlx.ui.view.outline.OutlineTreeTableRowFactory;
import name.ulbricht.dlx.ui.view.outline.OutlineView;
import name.ulbricht.dlx.ui.view.problems.ProblemItem;
import name.ulbricht.dlx.ui.view.problems.ProblemsView;
import name.ulbricht.dlx.ui.view.search.SearchView;
import name.ulbricht.dlx.util.TextComparison.Kind;
import name.ulbricht.dlx.util.TextComparison.Row;
import name.ulbricht.dlx.util.TextPosition;

@DisplayName("Main controller")
final class MainControllerTest {

    private static final String LOAD = "main.menu.build.compileAndLoad.text";
    private static final String MAIN_PROGRAM = "main.menu.build.mainProgram.text";
    private static final String RUN = "main.menu.run.run.text";
    private static final String PAUSE = "main.menu.run.pause.text";
    private static final String STEP = "main.menu.run.step.text";
    private static final String RESET = "main.menu.run.reset.text";
    private static final String STOP = "main.menu.run.stop.text";
    private static final String SAVE = "main.menu.file.save.text";

    private static final String CHANGED = ".text\ntrap 0\n";
    private static final String ENDLESS = ".text\naddi r4, r0, 7\nloop: trap 1\nj loop\n";

    @TempDir
    private Path dir;

    @BeforeEach
    void setUp() {
        ViewServices.userPreferences().putProcessorSpeed(ProcessorSpeed.OFF);
    }

    @AfterEach
    void tearDown() {
        ViewServices.userPreferences().putSession(Session.EMPTY);
        ViewServices.userPreferences().putProcessorSpeed(UserPreferences.DEFAULT_PROCESSOR_SPEED);
        ViewServices.userPreferences().putFormatOnSave(false);
    }

    @Test
    @DisplayName("the run actions follow the state of the processor")
    void runActions() throws Exception {
        final var window = open("endless.s", ENDLESS);
        assertEquals(List.of(LOAD, RESET), enabled(window));

        window.fire(LOAD);
        assertEquals(List.of(LOAD, RUN, STEP, RESET), enabled(window));

        window.fire(RUN);
        assertEquals(List.of(PAUSE, STOP), enabled(window));

        window.fire(PAUSE);
        assertEquals(List.of(LOAD, RUN, STEP, RESET), enabled(window));

        window.fire(RESET);
        assertEquals(List.of(LOAD, RESET), enabled(window));
    }

    @Test
    @DisplayName("keys and the mouse wheel change the font size of all editors")
    void zoom() throws Exception {
        final var window = open("main.s", ".text\n");
        final var size = EditorFont.DEFAULT.size();
        replaceCharacterKey(window);
        try {
            window.fire("main.menu.file.new.text");
            FxToolkit.run(() -> press(window.scene().getRoot(), KeyCode.ADD, true, false));
            assertFontSize(size + 1, window);
            window.fire("main.menu.view.increaseFontSize.text");
            assertFontSize(size + 2, window);
            FxToolkit.run(() -> press(window.scene().getRoot(), KeyCode.SUBTRACT, true, false));
            window.fire("main.menu.view.decreaseFontSize.text");
            assertFontSize(size, window);

            FxToolkit.run(() -> scroll(window, 25, true));
            assertFontSize(size, window);
            FxToolkit.run(() -> scroll(window, 25, true));
            assertFontSize(size + 1, window);
            FxToolkit.run(() -> scroll(window, 25, true));
            FxToolkit.run(() -> scroll(window, -25, true));
            FxToolkit.run(() -> scroll(window, 400, false));
            FxToolkit.run(() -> scroll(window, -25, true));
            assertFontSize(size + 1, window);

            FxToolkit.run(() -> press(window.scene().getRoot(), KeyCode.NUMPAD0, true, false));
            assertFontSize(size, window);
        } finally {
            ViewServices.userPreferences().putEditorFont(EditorFont.DEFAULT);
        }
    }

    private static void assertFontSize(final int size, final MainWindow window) throws Exception {
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> {
            final var editors = window.controller().getEditorTabs().getEditors();
            assertEquals(2, editors.size());
            window.scene().getRoot().applyCss();
            editors.forEach(editor -> assertEquals(size,
                    ((CodeArea) editor.getRoot().lookup("#sourceCodeArea")).getFont().getSize()));
        });
    }

    private static void scroll(final MainWindow window, final double distance, final boolean control) {
        final var root = editor(window).getRoot();
        Event.fireEvent(root, new ScrollEvent(ScrollEvent.SCROLL, 0, 0, 0, 0, false, control, false, false, true,
                false, 0, distance, 0, distance, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
                ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, new PickResult(root, 0, 0)));
    }

    @Test
    @DisplayName("the status bar counts the problems of all editors and shows them")
    void problemsButton() throws Exception {
        final var window = open("main.s", ".text\nadd oops\n");
        window.fire("main.menu.file.new.text");
        FxToolkit.run(() -> {
            final var root = window.scene().getRoot();
            final var problems = (Button) root.lookup("#problemsButton");
            final var count = window.controller().getEditorTabs().getEditors().getFirst().getViewModel()
                    .getDiagnostics().size();
            assertTrue(count > 0);
            assertEquals(Messages.getString("main.problems.pattern").formatted(count), problems.getText());

            window.menuItem("main.menu.view.console.text").fire();
            problems.fire();
            assertTrue(window.tabs().filter(tab -> tab.getUserData() instanceof ProblemsView)
                    .allMatch(Tab::isSelected));

            final var position = (Button) root.lookup("#editPositionButton");
            assertTrue(position.isVisible());
            window.menuItem("main.menu.file.close.text").fire();
            window.menuItem("main.menu.file.close.text").fire();
            assertFalse(position.isVisible());
            assertEquals(Messages.getString("main.problems.pattern").formatted(0), problems.getText());
        });
    }

    @Test
    @DisplayName("only the message of a problem is shortened in a narrow status bar")
    void statusBar() throws Exception {
        final var window = open("main.s", ".text\nadd oops\n");
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> {
            window.menuItem("main.menu.edit.nextProblem.text").fire();
            final var root = window.scene().getRoot();
            root.applyCss();
            root.resize(550, 600);
            root.layout();

            for (final var id : List.of("#statusLabel", "#cyclesLabel", "#programCounterLabel", "#problemsButton",
                    "#editPositionButton")) {
                final var label = (Labeled) root.lookup(id);
                assertTrue(label.getWidth() >= label.prefWidth(-1), id);
            }
            final var problem = (Label) root.lookup("#problemLabel");
            assertFalse(problem.getText().isEmpty());
            assertTrue(problem.getWidth() < problem.prefWidth(-1));
        });
    }

    @Test
    @DisplayName("a program that has ended cannot be continued")
    void halted() throws Exception {
        final var window = open("end.s", ".text\ntrap 0\n");
        window.fire(LOAD);
        window.fire(RUN);

        MainWindow.waitUntil(window.controller()::isCanReset);

        assertEquals(List.of(LOAD, RESET), enabled(window));
    }

    @Test
    @DisplayName("stopping a program clears its output")
    void stop() throws Exception {
        final var window = open("endless.s", ENDLESS);
        window.fire(LOAD);
        window.fire(RUN);
        MainWindow.waitUntil(() -> Boolean.valueOf(!ViewServices.console().snapshot().isEmpty()));

        window.fire(STOP);

        assertEquals("", ViewServices.console().snapshot());
        assertEquals(List.of(LOAD, RESET), enabled(window));
    }

    @Test
    @DisplayName("a changed program can be saved")
    void save() throws Exception {
        final var window = open("main.s", ".text\n");
        assertFalse(window.isEnabled(SAVE));

        edit(window);
        assertTrue(window.isEnabled(SAVE));
        window.fire(SAVE);

        assertFalse(window.isEnabled(SAVE));
        assertEquals(CHANGED, Files.readString(this.dir.resolve("main.s")));
    }

    @Test
    @DisplayName("the menu formats the program, and saving does it only if the user prefers that")
    void format() throws Exception {
        final var file = this.dir.resolve("main.s");
        final var window = open("main.s", ".text\n");
        edit(window);
        window.fire(SAVE);
        assertEquals(CHANGED, Files.readString(file));

        window.fire("main.menu.edit.format.text");
        final var formatted = FxToolkit.call(() -> editor(window).getViewModel().getSource());
        assertEquals("        .text\n        trap    0\n", formatted);

        ViewServices.userPreferences().putFormatOnSave(true);
        FxToolkit.run(() -> type(editor(window), CHANGED + "nop\n"));
        window.fire(SAVE);
        assertEquals(formatted + "        nop\n", Files.readString(file));
        assertFalse(window.isEnabled(SAVE));
    }

    @Test
    @DisplayName("the keys for lines change the source only in the editor")
    void lineKeys() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        replaceCharacterKey(window);
        window.fire("main.menu.edit.find.text");
        FxToolkit.run(() -> {
            final var area = (CodeArea) editor(window).getRoot().getChildrenUnmodifiable().getFirst();
            press(editor(window).getRoot().lookup("#queryField"), KeyCode.D, true, false);
            assertEquals(".text\ntrap 0\n", area.getText());

            press(area, KeyCode.D, true, false);
            assertEquals(".text\n.text\ntrap 0\n", area.getText());
            press(area, KeyCode.DOWN, false, true);
            assertEquals(".text\ntrap 0\n.text\n", area.getText());
            press(area, KeyCode.UP, false, true);
            press(area, KeyCode.UP, false, true);
            assertEquals(".text\n.text\ntrap 0\n", area.getText());
        });
        window.fire("main.menu.edit.deleteLines.text");
        window.fire("main.menu.edit.toggleComment.text");
        assertEquals("; .text\ntrap 0\n", FxToolkit.call(() -> editor(window).getViewModel().getSource()));
    }

    /// Without a keyboard, the test platform cannot find the key of a character.
    private static void replaceCharacterKey(final MainWindow window) throws Exception {
        FxToolkit.run(() -> window.menuItem("main.menu.edit.toggleComment.text")
                .setAccelerator(new KeyCodeCombination(KeyCode.F12)));
    }

    private static void press(final Node target, final KeyCode code, final boolean control, final boolean alt) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, control, alt, false));
    }

    @Test
    @DisplayName("go to line shows the entered position")
    void goToLine() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        final var seen = new ArrayList<Object>();
        FxToolkit.run(() -> {
            Platform.runLater(() -> {
                final var dialog = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
                final var field = (TextField) dialog.lookup(".text-field");
                final var button = (Button) dialog.lookupButton(ButtonType.OK);
                seen.add(field.getText());
                field.setText("x");
                seen.add(Boolean.valueOf(button.isDisabled()));
                field.setText("2:4");
                button.fire();
            });
            window.menuItem("main.menu.edit.goToLine.text").fire();
            assertEquals(new TextPosition(1, 3), editor(window).getEditPosition());
        });
        assertEquals(List.of("1", Boolean.TRUE), seen);
    }

    @ParameterizedTest
    @CsvSource({ "OK_DONE, true", "CANCEL_CLOSE, false" })
    @DisplayName("changes of another program are overwritten only after a question")
    void saveOverForeignChange(final ButtonBar.ButtonData answer, final boolean saves) throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);
        final var file = Files.writeString(this.dir.resolve("main.s"), "; foreign\n");

        FxToolkit.run(() -> {
            answerDialog(answer);
            window.menuItem(SAVE).fire();
        });

        assertEquals(saves ? CHANGED : "; foreign\n", Files.readString(file));
        assertEquals(Boolean.valueOf(!saves), Boolean.valueOf(window.isEnabled(SAVE)));
    }

    @ParameterizedTest
    @CsvSource({ "OK_DONE, true", "CANCEL_CLOSE, false" })
    @DisplayName("different line ends are replaced only after a question")
    void saveMixedLineEnds(final ButtonBar.ButtonData answer, final boolean saves) throws Exception {
        final var mixed = ".text\n; line\r\n";
        final var window = open("main.s", mixed);
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(answer);
            window.menuItem(SAVE).fire();
        });

        assertEquals(saves ? ".text\r\n; line\r\ntrap 0\r\n" : mixed, Files.readString(this.dir.resolve("main.s")));
    }

    @Test
    @DisplayName("an included file that another program changed updates the program that includes it")
    void includeChangedOnDisk() throws Exception {
        final var main = Files.writeString(this.dir.resolve("main.s"), ".include \"part.s\"\n");
        final var window = open("part.s", ".text\ntrap 0\n");
        ViewServices.userPreferences().addRecentFile(main);
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> window.recentFile().fire());
        Files.writeString(this.dir.resolve("part.s"), ".text\ntrap 1\ntrap 0\n");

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
        final var part = Files.writeString(this.dir.resolve("part.s"), ".text\ntrap 0\n");
        final var window = open("main.s", ".include \"part.s\"\n");
        Files.writeString(part, ".text\ntrap 1\ntrap 0\n");

        FxToolkit.run(() -> window.controller().getEditorTabs().checkFiles());

        MainWindow.waitUntil(() -> Boolean.valueOf(
                editor(window).getViewModel().getParsedProgram().code().size() == 2));
    }

    @Test
    @DisplayName("a missing label is found after every edit without compiling")
    void checkedAfterTyping() throws Exception {
        final var window = open("main.s", ".text\nj end\n");
        MainWindow.waitUntil(() -> Boolean.valueOf(problems(window) == 1));

        // The parsed program stays the same, because the comment is behind it
        FxToolkit.run(() -> {
            editor(window).getViewModel().sourceProperty().set(".text\nj end\n; comment\n");
            assertEquals(0, problems(window));
        });
        MainWindow.waitUntil(() -> Boolean.valueOf(problems(window) == 1));

        FxToolkit.run(() -> editor(window).getViewModel().sourceProperty().set(".text\nend: j end\n"));
        Thread.sleep(700);
        FxToolkit.run(() -> assertEquals(0, problems(window)));
    }

    @Test
    @DisplayName("an included file is checked on its own only while no open program includes it")
    void checkedAsPart() throws Exception {
        final var main = Files.writeString(this.dir.resolve("main.s"), ".include \"part.s\"\n.text\nend: trap 0\n");
        final var window = open("part.s", ".text\nj end\n");
        final var part = FxToolkit.call(() -> editor(window).getViewModel());
        MainWindow.waitUntil(() -> Boolean.valueOf(part.getDiagnostics().size() == 1));

        FxToolkit.run(() -> window.controller().getEditorTabs().open(main));
        MainWindow.waitUntil(() -> Boolean.valueOf(part.getDiagnostics().isEmpty()));
        FxToolkit.run(() -> assertEquals(0, problems(window)));
    }

    private static int problems(final MainWindow window) {
        return editor(window).getViewModel().getDiagnostics().size();
    }

    @Test
    @DisplayName("the main program is compiled whatever tab is selected, until its tab is closed")
    void mainProgram() throws Exception {
        final var part = Files.writeString(this.dir.resolve("part.s"), ".text\nj end\n");
        final var window = open("main.s", ".include \"part.s\"\n.text\nend: trap 0\n");
        final var tabs = window.controller().getEditorTabs();
        final var main = FxToolkit.call(() -> editor(window));
        final var item = (CheckMenuItem) window.menuItem(MAIN_PROGRAM);
        window.fire(MAIN_PROGRAM);
        assertTrue(item.isSelected());

        FxToolkit.run(() -> tabs.open(part));
        assertFalse(item.isSelected());
        assertEquals(List.of("main.s"), mainTabs(window));
        // On its own, the included file has a missing label
        window.fire(LOAD);
        assertNotNull(main.getViewModel().getCompiledProgram());
        assertTrue(window.isEnabled(RUN));

        FxToolkit.run(() -> window.tabs().filter(tab -> tab.getUserData() == main).findFirst()
                .ifPresent(tab -> tab.getTabPane().getTabs().remove(tab)));
        assertEquals("part.s", FxToolkit.call(() -> tabs.getProgramEditor().orElseThrow().getName()));
    }

    @Test
    @DisplayName("another main program replaces the first one, and choosing it again ends this")
    void changeMainProgram() throws Exception {
        final var other = Files.writeString(this.dir.resolve("other.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        window.fire(MAIN_PROGRAM);
        FxToolkit.run(() -> window.controller().getEditorTabs().open(other));

        window.fire(MAIN_PROGRAM);
        assertEquals(List.of("other.s"), mainTabs(window));

        window.fire(MAIN_PROGRAM);
        assertEquals(List.of(), mainTabs(window));
    }

    /// {@return the titles of the tabs that are marked as the main program}
    private static List<String> mainTabs(final MainWindow window) throws Exception {
        return FxToolkit.call(() -> window.tabs().filter(tab -> tab.getStyleClass().contains("main-program"))
                .map(Tab::getText).toList());
    }

    @Test
    @DisplayName("compiling right after returning to the window uses the changed file")
    void compileDuringCheck() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        Files.writeString(this.dir.resolve("main.s"), ".text\ntrap 1\ntrap 0\n");

        FxToolkit.run(() -> {
            window.controller().getEditorTabs().checkFiles();
            window.menuItem(LOAD).fire();
            assertEquals(".text\ntrap 1\ntrap 0\n", editor(window).getViewModel().getSource());
        });
    }

    @ParameterizedTest
    @CsvSource({ "NO, 1", "CANCEL_CLOSE, 2" })
    @DisplayName("closing the active tab asks for changes and leaves the other one")
    void closeTab(final ButtonBar.ButtonData answer, final int remaining) throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.file.new.text");
        FxToolkit.run(() -> {
            type(editor(window), CHANGED);
            answerDialog(answer);
            window.menuItem("main.menu.file.close.text").fire();
            assertEquals(remaining, window.controller().getEditorTabs().getEditors().size());
        });
    }

    @Test
    @DisplayName("the editor below a closed tab keeps its position")
    void closeKeepsPosition() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        final var position = new TextPosition(1, 3);
        FxToolkit.run(() -> {
            assertEquals(new TextPosition(0, 0), editor(window).getEditPosition());
            editor(window).showEditPosition(position);
        });
        window.fire("main.menu.file.new.text");
        window.fire("main.menu.file.close.text");
        FxToolkit.run(() -> { });
        FxToolkit.run(() -> assertEquals(position, editor(window).getEditPosition()));
    }

    @Test
    @DisplayName("the last tab can be closed, then there is nothing to close")
    void closeLastTab() throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.file.close.text");
        assertEquals(List.of(), window.controller().getEditorTabs().getEditors());
        assertFalse(window.isEnabled("main.menu.file.close.text"));
    }

    @Test
    @DisplayName("the start page is shown without an editor and opens files")
    void startPage() throws Exception {
        final var window = open("my_main.s", ".text\n");
        final var stage = show(window);
        try {
            FxToolkit.run(() -> { });
            final var page = FxToolkit.call(() -> window.scene().lookup("#startRoot"));
            FxToolkit.run(() -> {
                assertFalse(page.isVisible());
                window.menuItem("main.menu.file.close.text").fire();
                assertTrue(page.isVisible());

                assertTrue(links(page, "#examplesBox").stream().anyMatch(link -> "hello.s".equals(link.getText())));
                final var recent = links(page, "#recentFilesBox").getFirst();
                assertEquals("my_main.s", recent.getText());
                recent.fire();
                assertFalse(page.isVisible());
                assertEquals("my_main.s", editor(window).getViewModel().getName());
            });
            FxToolkit.run(() -> { });
            FxToolkit.run(() -> assertInstanceOf(CodeArea.class, window.scene().getFocusOwner()));
        } finally {
            FxToolkit.run(() -> stage.setScene(null));
        }
    }

    private static List<Hyperlink> links(final Node page, final String box) {
        return ((Parent) page.lookup(box)).getChildrenUnmodifiable().stream().map(Hyperlink.class::cast).toList();
    }

    @Test
    @DisplayName("unsaved changes are compared with the file")
    void compareWithFile() throws Exception {
        final var window = open("main.s", ".text\n");
        assertFalse(window.isEnabled("main.menu.file.compare.text"));
        show(window);
        edit(window);
        final var rows = new ArrayList<Row>();
        FxToolkit.run(() -> {
            Platform.runLater(() -> {
                final var dialog = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
                ((TableView<?>) dialog.getContent()).getItems().stream().map(Row.class::cast).forEach(rows::add);
                ((Button) dialog.lookupButton(ButtonType.CLOSE)).fire();
            });
            window.menuItem("main.menu.file.compare.text").fire();
        });
        assertEquals(List.of(Kind.EQUAL, Kind.ADDED, Kind.EQUAL), rows.stream().map(Row::kind).toList());
        assertEquals("trap 0", rows.get(1).newLine().text());
    }

    @Test
    @DisplayName("changes on the disk are noticed while the window stays in use")
    void watchDisk() throws Exception {
        final var window = open("main.s", ".text\n");
        final var stage = show(window);
        MainWindow.waitUntil(() -> Boolean.valueOf(window.scene().getWindow() == stage));
        FxToolkit.run(() -> { });
        Files.writeString(this.dir.resolve("main.s"), "; changed\n");
        MainWindow.waitUntil(() -> Boolean.valueOf("; changed\n".equals(editor(window).getViewModel().getSource())));
        FxToolkit.run(() -> window.controller().windowHiding(new WindowEvent(stage, WindowEvent.WINDOW_HIDING)));
    }

    @Test
    @DisplayName("closing right after returning to the window asks about the source of a deleted file")
    void closeDuringCheck() throws Exception {
        final var window = open("main.s", ".text\n");
        Files.delete(this.dir.resolve("main.s"));

        FxToolkit.run(() -> {
            window.controller().getEditorTabs().checkFiles();
            answerDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
            assertTrue(closeRequest(window).isConsumed());
        });
    }

    @ParameterizedTest
    @CsvSource({ "OK_DONE, false", "CANCEL_CLOSE, true" })
    @DisplayName("a program whose file does not answer is closed only after a question")
    void closeUnchecked(final ButtonBar.ButtonData answer, final boolean staysOpen) throws Exception {
        final var window = open("main.s", ".text\n");

        FxToolkit.run(() -> {
            editor(window).getViewModel().checkFile(_ -> { }, Runnable::run);
            answerDialog(answer);
            assertEquals(Boolean.valueOf(staysOpen), Boolean.valueOf(closeRequest(window).isConsumed()));
        });
    }

    @Test
    @DisplayName("compiling waits for a file that the changed program includes only now")
    void compileNewInclude() throws Exception {
        final var main = Files.writeString(this.dir.resolve("main.s"), ".text\ntrap 0\n");
        final var window = open("part.s", ".text\ntrap 0\n");
        final var part = FxToolkit.call(() -> editor(window).getViewModel());
        FxToolkit.run(() -> window.controller().getEditorTabs().open(main));
        Files.writeString(main, ".include \"part.s\"\n");
        Files.writeString(this.dir.resolve("part.s"), ".text\ntrap 1\ntrap 0\n");

        FxToolkit.run(() -> {
            part.checkFile(task -> Thread.ofPlatform().start(() -> {
                pause();
                task.run();
            }), Platform::runLater);
            editor(window).getViewModel().checkFile(Runnable::run, Platform::runLater);
            window.menuItem(LOAD).fire();
            assertEquals(2, editor(window).getViewModel().getParsedProgram().code().size());
        });
    }

    private static void pause() {
        try {
            Thread.sleep(300);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("an opened folder is shown, gets saved files and is shown again after a restart")
    void folder() throws Exception {
        final var window = open("main.s", ".text\n");
        assertTrue(folderView(window).isEmpty());
        try {
            FxToolkit.run(() -> window.controller().openFolder(this.dir));
            final var root = folderView(window).orElseThrow().getViewModel().getRoot();
            MainWindow.waitUntil(() -> Boolean.valueOf(root.getChildren().size() == 1));

            FxToolkit.run(() -> window.controller().getEditorTabs().saveAs(editor(window), this.dir.resolve("new.s")));
            MainWindow.waitUntil(() -> Boolean.valueOf(root.getChildren().size() == 2));

            final var restarted = folderView(open("main.s", ".text\n")).orElseThrow().getViewModel().getRoot();
            MainWindow.waitUntil(() -> Boolean.valueOf(restarted.getChildren().size() == 2));
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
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

                window.controller().openFolder(this.dir);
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
    @DisplayName("open editors follow a renamed folder and keep their unsaved changes")
    void renameFolder() throws Exception {
        final var lib = Files.createDirectory(this.dir.resolve("lib"));
        final var window = open("lib/part.s", ".text\n");
        edit(window);

        FxToolkit.call(() -> {
            window.controller().getEditorTabs().rename(lib, this.dir.resolve("other"));
            assertEquals(this.dir.resolve("other/part.s"), editor(window).getViewModel().getFile());
            assertTrue(editor(window).getViewModel().isDirty());
            return null;
        });
        window.fire(SAVE);

        assertEquals(CHANGED, Files.readString(this.dir.resolve("other/part.s")));
        assertFalse(Files.exists(lib));
        assertEquals(this.dir.resolve("other/part.s"), ViewServices.userPreferences().getRecentFiles().getFirst());
    }

    @Test
    @DisplayName("a program notices that an included file was renamed, deleted or created")
    void changeInclude() throws Exception {
        final var part = Files.writeString(this.dir.resolve("part.s"), ".text\ntrap 0\n");
        final var other = this.dir.resolve("other.s");
        final var window = open("main.s", ".include \"part.s\"\n");

        FxToolkit.call(() -> {
            final var tabs = window.controller().getEditorTabs();
            final var diagnostics = editor(window).getViewModel().getDiagnostics();
            assertTrue(diagnostics.isEmpty());
            tabs.rename(part, other);
            assertEquals(1, diagnostics.size());
            tabs.rename(other, part);
            assertTrue(diagnostics.isEmpty());
            tabs.delete(part);
            assertEquals(1, diagnostics.size());
            tabs.createFile(part);
            assertTrue(diagnostics.isEmpty());
            return null;
        });
    }

    @Test
    @DisplayName("the source of a deleted file stays in its editor, and no other file gets its name")
    void deleteOpenFile() throws Exception {
        final var window = open("main.s", ".text\n");
        final var main = this.dir.resolve("main.s");
        final var other = Files.writeString(this.dir.resolve("other.s"), "; other\n");

        FxToolkit.call(() -> {
            window.controller().getEditorTabs().delete(main);
            return null;
        });
        MainWindow.waitUntil(() -> Boolean.valueOf(editor(window).getViewModel().isDirty()));

        FxToolkit.run(() -> {
            final var tabs = window.controller().getEditorTabs();
            assertEquals(".text\n", editor(window).getViewModel().getSource());
            assertThrows(FileAlreadyExistsException.class, () -> tabs.rename(other, main));
            assertThrows(FileAlreadyExistsException.class, () -> tabs.createFile(main));
        });
        assertTrue(Files.exists(other));
        assertFalse(Files.exists(main));
    }

    private static Optional<FolderView> folderView(final MainWindow window) {
        return window.tabs().map(Tab::getUserData).filter(FolderView.class::isInstance).map(FolderView.class::cast)
                .findFirst();
    }

    @Test
    @DisplayName("the search finds unsaved text and shows a match in its editor, which is opened if necessary")
    void findInFiles() throws Exception {
        Files.writeString(this.dir.resolve("part.s"), ".text\nadd r1, r2, r3\n");
        final var window = open("main.s", ".text\n");
        try {
            FxToolkit.run(() -> {
                window.controller().openFolder(this.dir);
                type(editor(window), "\n  add r4, r5, r6\n");
            });
            window.fire("main.menu.file.new.text");
            FxToolkit.run(() -> type(editor(window), "add r7, r8, r9\n"));
            window.fire("main.menu.edit.findInFiles.text");

            final var root = view(window, SearchView.class).getRoot();
            final var query = (TextField) root.lookup("#queryField");
            final var tree = (TreeView<?>) root.lookup("#searchTreeView");
            FxToolkit.run(() -> {
                query.setText("add r");
                query.fireEvent(new ActionEvent());
            });
            MainWindow.waitUntil(() -> Boolean.valueOf(tree.getRoot().getChildren().size() == 3));

            final var names = List.of("main.s", "part.s", FxToolkit.call(() -> editor(window).getName()));
            final var lines = List.of(1, 1, 0);
            for (var i = 0; i < names.size(); i++) {
                final var file = i;
                FxToolkit.run(() -> {
                    select(tree, file);
                    tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false,
                            false));
                    assertEquals(names.get(file), editor(window).getName());
                    final var codeArea = (CodeArea) editor(window).getRoot().lookup("#sourceCodeArea");
                    final var selection = codeArea.getSelection();
                    assertEquals(lines.get(file), selection.getMin().index());
                    assertEquals("add r", codeArea.getPlainText(selection.getMin().index())
                            .substring(selection.getMin().offset(), selection.getMax().offset()));
                });
            }

            // The text can have become shorter since the search
            FxToolkit.run(() -> {
                type(editor(window), "a");
                select(tree, 2);
                tree.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            });
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
    }

    @Test
    @DisplayName("quick open shows the files of the open folder and opens the selected one")
    void quickOpen() throws Exception {
        Files.createDirectories(this.dir.resolve("lib"));
        Files.writeString(this.dir.resolve("lib/part.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        try {
            FxToolkit.run(() -> window.controller().openFolder(this.dir));
            Platform.runLater(() -> window.menuItem("main.menu.file.quickOpen.text").fire());
            MainWindow.waitUntil(() -> Boolean.valueOf(quickOpenList() != null));
            FxToolkit.run(() -> ((TextField) quickOpenList().getScene().lookup("#queryField")).setText("par"));
            MainWindow.waitUntil(() -> Boolean.valueOf(quickOpenList().getItems().size() == 1));
            FxToolkit.run(() -> quickOpenList().fireEvent(
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false)));

            MainWindow.waitUntil(() -> Boolean.valueOf("part.s".equals(editor(window).getName())));
        } finally {
            ViewServices.userPreferences().putFolder(null);
        }
    }

    private static ListView<?> quickOpenList() {
        return Window.getWindows().stream()
                .map(shown -> (ListView<?>) shown.getScene().lookup("#filesListView"))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static <T> void select(final TreeView<T> tree, final int file) {
        tree.getSelectionModel().select(tree.getRoot().getChildren().get(file).getChildren().getFirst());
    }

    @Test
    @DisplayName("a problem in an included file opens this file at the position of the problem")
    void showProblemOfInclude() throws Exception {
        Files.writeString(this.dir.resolve("part.s"), ".text\n  ?\n");
        final var window = open("main.s", ".include \"part.s\"\n");

        FxToolkit.run(() -> showIncludedPosition(window));

        FxToolkit.run(() -> {
            assertEquals("part.s", editor(window).getName());
            assertEquals(new TextPosition(1, 2), editor(window).getEditPosition());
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
            assertEquals("", Files.readString(this.dir.resolve("lib/part.s")));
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
            assertTrue(Files.notExists(this.dir.resolve("a.s")));
        });
    }

    @Test
    @DisplayName("a missing file that was created meanwhile is opened as it is")
    void createExistingInclude() throws Exception {
        final var window = open("main.s", ".include \"part.s\"\n");

        FxToolkit.call(() -> {
            final var program = editor(window).getViewModel();
            selectProblem(window);
            Files.writeString(this.dir.resolve("part.s"), "trap 0\n");
            openMenu(window).fire();

            assertEquals("part.s", editor(window).getName());
            assertEquals("trap 0\n", Files.readString(this.dir.resolve("part.s")));
            assertEquals(List.of(), program.getDiagnostics());
            return null;
        });
    }

    @Test
    @DisplayName("a missing file that cannot be created is reported")
    void createMissingIncludeFails() throws Exception {
        Files.writeString(this.dir.resolve("lib"), "a file, not a folder");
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

    @Test
    @DisplayName("the caret stays where it is if the included file cannot be opened")
    void showProblemOfMissingInclude() throws Exception {
        final var part = Files.writeString(this.dir.resolve("part.s"), ".text\n  ?\n");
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
    @DisplayName("an underscore in the name of a recent file is shown")
    void recentFile() throws Exception {
        final var window = open("my_program.s", ".text\n");

        FxToolkit.run(() -> {
            assertFalse(window.recentFile().isMnemonicParsing());
            assertTrue(window.recentFile().getText().endsWith("my_program.s"));
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    @DisplayName("a recent file that cannot be opened is removed only if it does not exist")
    void unreadableRecentFile(final boolean exists) throws Exception {
        final var window = open("main.s", ".text\n");
        final var file = this.dir.resolve("other.s");
        if (exists) {
            Files.write(file, new byte[] { (byte) 0xFC });
        }
        ViewServices.userPreferences().addRecentFile(file);

        FxToolkit.run(() -> Platform.runLater(() -> window.recentFile().fire()));

        MainWindow.waitUntil(() -> Boolean.valueOf(closeMessage("main.open.error")));
        assertEquals(Boolean.valueOf(exists),
                Boolean.valueOf(ViewServices.userPreferences().getRecentFiles().contains(file)));
    }

    @Test
    @DisplayName("typing leaves no messages in the log at the default level")
    void quietTyping() throws Exception {
        final var window = open("main.s", ".text\n.include\nadd r1 r2\n\"\n");

        try (var lexer = new LogCapture(Lexer.class);
                var linker = new LogCapture(Linker.class);
                var parser = new LogCapture(Parser.class)) {
            edit(window);

            for (final var capture : List.of(lexer, linker, parser)) {
                assertFalse(capture.messages().isEmpty());
                assertEquals(List.of(),
                        capture.messages().stream().filter(message -> !message.startsWith("FINE ")).toList());
            }
        }
    }

    @ParameterizedTest
    @CsvSource({ "YES, true, true", "NO, true, false", "CANCEL_CLOSE, false, false" })
    @DisplayName("closing a changed program saves it, discards the change or is cancelled")
    void unsavedChange(final ButtonBar.ButtonData answer, final boolean closes, final boolean saves)
            throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(answer);
            final var event = new Event(Tab.TAB_CLOSE_REQUEST_EVENT);
            editorTab(window).getOnCloseRequest().handle(event);
            assertEquals(Boolean.valueOf(!closes), Boolean.valueOf(event.isConsumed()));
        });

        assertEquals(saves ? CHANGED : ".text\n", Files.readString(this.dir.resolve("main.s")));
    }

    @Test
    @DisplayName("the window stays open if a changed program is not saved")
    void unsavedChangeOnExit() throws Exception {
        final var window = open("main.s", ".text\n");
        FxToolkit.run(() -> assertFalse(closeRequest(window).isConsumed()));
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.CANCEL_CLOSE);
            assertTrue(closeRequest(window).isConsumed());
        });
    }

    @Test
    @DisplayName("the window closes without saving if the changes are discarded")
    void discardChangeOnExit() throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.NO);
            assertFalse(closeRequest(window).isConsumed());
        });

        assertEquals(".text\n", Files.readString(this.dir.resolve("main.s")));
    }

    @Test
    @DisplayName("a program that cannot be saved stays open and changed")
    void saveFails() throws Exception {
        final var window = open("main.s", ".text\n");
        edit(window);
        // A folder with the name of the file
        Files.delete(this.dir.resolve("main.s"));
        Files.createDirectory(this.dir.resolve("main.s"));

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.YES);
            // The error message follows the question
            Platform.runLater(() -> answerDialog(ButtonBar.ButtonData.OK_DONE));
            assertTrue(closeRequest(window).isConsumed());
        });

        assertTrue(window.isEnabled(SAVE));
    }

    @Test
    @DisplayName("an element of an included file in the outline opens this file")
    void showOutlineOfInclude() throws Exception {
        Files.writeString(this.dir.resolve("part.s"), ".data\n  msg: .word 1\n");
        final var window = open("main.s", ".include \"part.s\"\n\n\n");

        FxToolkit.run(() -> activateFirstData(window));

        FxToolkit.run(() -> {
            assertEquals("part.s", editor(window).getName());
            assertEquals(1, editor(window).getEditPosition().line());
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

    private static WindowEvent closeRequest(final MainWindow window) {
        final var event = new WindowEvent(new Stage(), WindowEvent.WINDOW_CLOSE_REQUEST);
        window.controller().windowCloseRequest(event);
        return event;
    }

    /// Presses a button of the dialog that the current action opens.
    private static void answerDialog(final ButtonBar.ButtonData answer) {
        Platform.runLater(() -> {
            final var dialog = (DialogPane) Window.getWindows().getLast().getScene().getRoot();
            final var type = dialog.getButtonTypes().stream()
                    .filter(button -> button.getButtonData() == answer)
                    .findFirst().orElseThrow();
            ((Button) dialog.lookupButton(type)).fire();
        });
    }

    private static void edit(final MainWindow window) throws Exception {
        FxToolkit.run(() -> ((CodeArea) editor(window).getRoot().getChildrenUnmodifiable().getFirst())
                .appendText("trap 0\n"));
    }

    @Test
    @DisplayName("a new program is closed without a question until it is edited")
    void newProgram() throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.file.new.text");

        FxToolkit.run(() -> assertFalse(closeRequest(window).isConsumed()));
        assertFalse(window.isEnabled(SAVE));

        edit(window);
        assertTrue(window.isEnabled(SAVE));
    }

    @Test
    @DisplayName("an unchanged program can be saved under another name")
    void saveAs() throws Exception {
        final var window = open("main.s", ".text\n");
        final var copy = this.dir.resolve("copy.s");
        assertTrue(window.isEnabled("main.menu.file.saveAs.text"));

        FxToolkit.run(() -> assertTrue(window.controller().getEditorTabs().saveAs(editor(window), copy)));

        assertEquals(".text\n", Files.readString(copy));
        assertEquals(copy, ViewServices.userPreferences().getRecentFiles().getFirst());
    }

    @Test
    @DisplayName("a program is not saved onto a file that is open in another editor")
    void saveAsOpenFile() throws Exception {
        final var window = open("main.s", ".text\n");
        final var main = this.dir.resolve("main.s");
        window.fire("main.menu.file.new.text");

        FxToolkit.run(() -> {
            answerDialog(ButtonBar.ButtonData.OK_DONE);
            assertFalse(window.controller().getEditorTabs().saveAs(editor(window), main));
            assertNull(editor(window).getViewModel().getFile());
        });

        assertEquals(".text\n", Files.readString(main));
    }

    @Test
    @DisplayName("a program that fails is reported in a message")
    void failingProgram() throws Exception {
        final var window = open("main.s", ".text\nlw r1, -4(r0)\ntrap 0\n");
        window.fire(LOAD);

        window.fire(RUN);

        MainWindow.waitUntil(() -> Boolean.valueOf(closeMessage("main.run.error")));
        assertTrue(window.isEnabled(RUN));
    }

    @Test
    @DisplayName("a program that does not fit into the memory is reported in a message")
    void tooLargeProgram() throws Exception {
        final var window = open("main.s", ".data\n.space 0x10000\n.text\ntrap 0\n");

        FxToolkit.run(() -> Platform.runLater(() -> window.menuItem(LOAD).fire()));

        MainWindow.waitUntil(() -> Boolean.valueOf(closeMessage("main.load.error")));
        assertFalse(window.isEnabled(RUN));
    }

    @Test
    @DisplayName("the files of the last session are open again, without those that do not exist any more")
    void restoreSession() throws Exception {
        final var a = Files.writeString(this.dir.resolve("a.s"), ".text\n");
        final var b = Files.writeString(this.dir.resolve("b.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        final var recentFiles = List.copyOf(ViewServices.userPreferences().getRecentFiles());
        ViewServices.userPreferences().putSession(new Session(List.of(a, this.dir.resolve("gone.s"), b), a, b));

        final var stage = show(window);
        MainWindow.waitUntil(() -> Boolean.valueOf(names(window).size() == 3));

        assertEquals(List.of("main.s", "a.s", "b.s"), names(window));
        assertEquals("a.s", FxToolkit.call(() -> editor(window).getName()));
        assertEquals(recentFiles, ViewServices.userPreferences().getRecentFiles());

        FxToolkit.run(() -> window.controller().windowHiding(new WindowEvent(stage, WindowEvent.WINDOW_HIDING)));
        assertEquals(new Session(List.of(this.dir.resolve("main.s"), a, b), a, b),
                ViewServices.userPreferences().getSession());
    }

    @Test
    @DisplayName("without any file of the last session the start page is shown")
    void restoreNothing() throws Exception {
        final var window = open("main.s", ".text\n");
        FxToolkit.run(() -> {
            final var tab = window.tabs().filter(t -> t.getUserData() instanceof EditorView).findFirst().orElseThrow();
            tab.getTabPane().getTabs().remove(tab);
        });
        ViewServices.userPreferences().putSession(new Session(List.of(this.dir.resolve("gone.s")), null, null));

        show(window);
        MainWindow.waitUntil(() -> Boolean.valueOf(window.scene().lookup("#startRoot").isVisible()));

        assertEquals(List.of(), names(window));
    }

    @Test
    @DisplayName("files that are deleted, out of reach or cannot be read do not stay in the session")
    void restoreOutOfReach() throws Exception {
        final var main = this.dir.resolve("main.s");
        final var away = this.dir.resolve("drive/away.s");
        final var unreadable = Files.write(this.dir.resolve("binary.s"), new byte[] { (byte) 0xff });
        final var window = open("main.s", ".text\n");
        final var session = new EditorSession(window.controller().getEditorTabs(),
                task -> Thread.ofPlatform().start(task), Platform::runLater);
        final var restored = new AtomicBoolean();

        FxToolkit.run(() -> session.restore(
                new Session(List.of(away, unreadable, this.dir.resolve("gone.s")), away, away),
                () -> restored.set(true)));
        MainWindow.waitUntil(() -> Boolean.valueOf(restored.get()));
        assertEquals(new Session(List.of(main), main, null), FxToolkit.call(session::getSession));
    }

    @Test
    @DisplayName("a file that does not answer delays the others only shortly and is not lost")
    void restoreSlowFile() throws Exception {
        final var slow = Files.writeString(this.dir.resolve("slow.s"), ".text\n");
        final var b = Files.writeString(this.dir.resolve("b.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        final var held = new ArrayList<Runnable>();
        final var tabs = window.controller().getEditorTabs();
        final var session = new EditorSession(tabs, task -> {
            // The first task belongs to the first file
            if (held.isEmpty()) {
                held.add(task);
            } else {
                Thread.ofPlatform().start(task);
            }
        }, Platform::runLater);
        final var restored = new AtomicBoolean();

        FxToolkit.run(() -> session.restore(new Session(List.of(slow, b), slow, slow), () -> restored.set(true)));
        MainWindow.waitUntil(() -> Boolean.valueOf(restored.get()));
        assertEquals(List.of("main.s", "b.s"), names(window));
        assertEquals(List.of(this.dir.resolve("main.s"), b, slow), FxToolkit.call(session::getSession).files());
        assertEquals(slow, FxToolkit.call(session::getSession).mainFile());

        held.getFirst().run();
        MainWindow.waitUntil(() -> Boolean.valueOf(names(window).size() == 3));
        assertEquals("main.s", FxToolkit.call(() -> editor(window).getName()));
        assertEquals(3, FxToolkit.call(session::getSession).files().size());
        assertEquals("slow.s", FxToolkit.call(() -> tabs.getMainEditor().orElseThrow().getName()));
    }

    private static void type(final EditorView editor, final String source) {
        final var codeArea = (CodeArea) editor.getRoot().lookup("#sourceCodeArea");
        codeArea.replaceText(TextPos.ZERO, codeArea.getDocumentEnd(), source);
    }

    private static List<String> names(final MainWindow window) {
        return window.controller().getEditorTabs().getEditors().stream().map(EditorView::getName).toList();
    }

    private static Stage show(final MainWindow window) throws Exception {
        return FxToolkit.call(() -> {
            final var stage = new Stage();
            stage.setScene(window.scene());
            window.controller().windowShown(new WindowEvent(stage, WindowEvent.WINDOW_SHOWN));
            return stage;
        });
    }

    @Test
    @DisplayName("the menu opens the find bar of the active editor and is disabled without one")
    void find() throws Exception {
        final var window = open("main.s", ".text\n");
        window.fire("main.menu.edit.replace.text");
        assertTrue(FxToolkit.call(() -> Boolean.valueOf(
                editor(window).getRoot().lookup("#replaceRow").isVisible())).booleanValue());
        window.fire("main.menu.edit.find.text");
        assertFalse(FxToolkit.call(() -> Boolean.valueOf(
                editor(window).getRoot().lookup("#replaceRow").isVisible())).booleanValue());

        FxToolkit.run(() -> {
            final var tab = window.tabs().filter(t -> t.getUserData() instanceof EditorView).findFirst().orElseThrow();
            tab.getTabPane().getTabs().remove(tab);
        });
        assertFalse(window.isEnabled("main.menu.edit.find.text"));
        assertFalse(window.isEnabled("main.menu.edit.findNext.text"));
    }

    @Test
    @DisplayName("the window follows a change of the color scheme until it is hidden")
    void colorScheme() throws Exception {
        final var window = open("main.s", ".text\n");
        final var stage = show(window);

        // The automatic theme takes its value from the system, here it is set directly
        FxToolkit.run(() -> window.scene().getPreferences().setColorScheme(ColorScheme.DARK));
        FxToolkit.run(() -> assertTrue(window.scene().getStylesheets().getFirst().endsWith("dark.css")));
        FxToolkit.run(() -> window.scene().getPreferences().setColorScheme(ColorScheme.LIGHT));
        FxToolkit.run(() -> assertTrue(window.scene().getStylesheets().getFirst().endsWith("light.css")));

        FxToolkit.run(() -> {
            window.controller().windowHiding(new WindowEvent(stage, WindowEvent.WINDOW_HIDING));
            window.scene().getPreferences().setColorScheme(ColorScheme.DARK);
            assertTrue(window.scene().getStylesheets().getFirst().endsWith("light.css"));
        });
    }

    /// Closes the message that starts with the text of the given key.
    ///
    /// @return whether the message was shown
    private static boolean closeMessage(final String key) {
        final var text = Messages.getString(key).replace("%s", "");
        return List.copyOf(Window.getWindows()).stream()
                .filter(shown -> shown.getScene().getRoot() instanceof final DialogPane dialog
                        && dialog.getContentText().startsWith(text))
                .peek(shown -> ((Stage) shown).close())
                .count() > 0;
    }

    private MainWindow open(final String fileName, final String source) throws Exception {
        return new MainWindow(Files.writeString(this.dir.resolve(fileName), source));
    }

    private static List<String> enabled(final MainWindow window) throws Exception {
        final var enabled = new ArrayList<String>();
        for (final var key : List.of(LOAD, RUN, PAUSE, STEP, RESET, STOP)) {
            if (window.isEnabled(key)) {
                enabled.add(key);
            }
        }
        return enabled;
    }

    /// {@return the selected editor tab}
    private static Tab editorTab(final MainWindow window) {
        return window.tabs()
                .filter(tab -> tab.isSelected() && tab.getUserData() instanceof EditorView)
                .findFirst().orElseThrow();
    }

    /// {@return the view of the selected editor tab}
    private static EditorView editor(final MainWindow window) {
        return (EditorView) editorTab(window).getUserData();
    }

    private static <T> T view(final MainWindow window, final Class<T> type) {
        return window.tabs()
                .map(Tab::getUserData)
                .filter(type::isInstance)
                .map(type::cast)
                .findFirst().orElseThrow();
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
