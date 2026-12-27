package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Tab;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.ViewServices;

@DisplayName("Running programs")
final class RunProgramTest extends MainWindowTestBase {

    private static final String LOAD = "main.menu.build.compileAndLoad.text";
    private static final String MAIN_PROGRAM = "main.menu.build.mainProgram.text";
    private static final String RUN = "main.menu.run.run.text";
    private static final String PAUSE = "main.menu.run.pause.text";
    private static final String STEP = "main.menu.run.step.text";
    private static final String RESET = "main.menu.run.reset.text";
    private static final String STOP = "main.menu.run.stop.text";
    private static final String ENDLESS = ".text\naddi r4, r0, 7\nloop: trap 1\nj loop\n";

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
    @DisplayName("the main program is compiled whatever tab is selected, until its tab is closed")
    void mainProgram() throws Exception {
        final var part = Files.writeString(dir().resolve("part.s"), ".text\nj end\n");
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
        final var other = Files.writeString(dir().resolve("other.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        window.fire(MAIN_PROGRAM);
        FxToolkit.run(() -> window.controller().getEditorTabs().open(other));

        window.fire(MAIN_PROGRAM);
        assertEquals(List.of("other.s"), mainTabs(window));

        window.fire(MAIN_PROGRAM);
        assertEquals(List.of(), mainTabs(window));
    }

    @Test
    @DisplayName("compiling right after returning to the window uses the changed file")
    void compileDuringCheck() throws Exception {
        final var window = open("main.s", ".text\ntrap 0\n");
        Files.writeString(dir().resolve("main.s"), ".text\ntrap 1\ntrap 0\n");

        FxToolkit.run(() -> {
            window.controller().getEditorTabs().checkFiles();
            window.menuItem(LOAD).fire();
            assertEquals(".text\ntrap 1\ntrap 0\n", editor(window).getViewModel().getSource());
        });
    }

    @Test
    @DisplayName("compiling waits for a file that the changed program includes only now")
    void compileNewInclude() throws Exception {
        final var main = Files.writeString(dir().resolve("main.s"), ".text\ntrap 0\n");
        final var window = open("part.s", ".text\ntrap 0\n");
        final var part = FxToolkit.call(() -> editor(window).getViewModel());
        FxToolkit.run(() -> window.controller().getEditorTabs().open(main));
        Files.writeString(main, ".include \"part.s\"\n");
        Files.writeString(dir().resolve("part.s"), ".text\ntrap 1\ntrap 0\n");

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

    /// {@return the titles of the tabs that are marked as the main program}
    private static List<String> mainTabs(final MainWindow window) throws Exception {
        return FxToolkit.call(() -> window.tabs().filter(tab -> tab.getStyleClass().contains("main-program"))
                .map(Tab::getText).toList());
    }

    private static void pause() {
        try {
            Thread.sleep(300);
        } catch (InterruptedException _) {
            Thread.currentThread().interrupt();
        }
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
}
