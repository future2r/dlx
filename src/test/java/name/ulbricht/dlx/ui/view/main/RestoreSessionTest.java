package name.ulbricht.dlx.ui.view.main;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.application.Platform;
import javafx.stage.WindowEvent;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.config.Session;
import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.editor.EditorView;

@DisplayName("Restoring the last session")
final class RestoreSessionTest extends MainWindowTestBase {

    @Test
    @DisplayName("the files of the last session are open again, without those that do not exist any more")
    void restoreSession() throws Exception {
        final var a = Files.writeString(dir().resolve("a.s"), ".text\n");
        final var b = Files.writeString(dir().resolve("b.s"), ".text\n");
        final var window = open("main.s", ".text\n");
        final var recentFiles = List.copyOf(ViewServices.userPreferences().getRecentFiles());
        ViewServices.userPreferences().putSession(new Session(List.of(a, dir().resolve("gone.s"), b), a, b));

        final var stage = show(window);
        MainWindow.waitUntil(() -> Boolean.valueOf(names(window).size() == 3));

        assertEquals(List.of("main.s", "a.s", "b.s"), names(window));
        assertEquals("a.s", FxToolkit.call(() -> editor(window).getName()));
        assertEquals(recentFiles, ViewServices.userPreferences().getRecentFiles());

        FxToolkit.run(() -> window.controller().windowHiding(new WindowEvent(stage, WindowEvent.WINDOW_HIDING)));
        assertEquals(new Session(List.of(dir().resolve("main.s"), a, b), a, b),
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
        ViewServices.userPreferences().putSession(new Session(List.of(dir().resolve("gone.s")), null, null));

        show(window);
        MainWindow.waitUntil(() -> Boolean.valueOf(window.scene().lookup("#startRoot").isVisible()));

        assertEquals(List.of(), names(window));
    }

    @Test
    @DisplayName("files that are deleted, out of reach or cannot be read do not stay in the session")
    void restoreOutOfReach() throws Exception {
        final var main = dir().resolve("main.s");
        final var away = dir().resolve("drive/away.s");
        final var unreadable = Files.write(dir().resolve("binary.s"), new byte[] { (byte) 0xff });
        final var window = open("main.s", ".text\n");
        final var session = new EditorSession(window.controller().getEditorTabs(),
                task -> Thread.ofPlatform().start(task), Platform::runLater);
        final var restored = new AtomicBoolean();

        FxToolkit.run(() -> session.restore(
                new Session(List.of(away, unreadable, dir().resolve("gone.s")), away, away),
                () -> restored.set(true)));
        MainWindow.waitUntil(() -> Boolean.valueOf(restored.get()));
        assertEquals(new Session(List.of(main), main, null), FxToolkit.call(session::getSession));
    }

    @Test
    @DisplayName("a file that does not answer delays the others only shortly and is not lost")
    void restoreSlowFile() throws Exception {
        final var slow = Files.writeString(dir().resolve("slow.s"), ".text\n");
        final var b = Files.writeString(dir().resolve("b.s"), ".text\n");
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
        assertEquals(List.of(dir().resolve("main.s"), b, slow), FxToolkit.call(session::getSession).files());
        assertEquals(slow, FxToolkit.call(session::getSession).mainFile());

        held.getFirst().run();
        MainWindow.waitUntil(() -> Boolean.valueOf(names(window).size() == 3));
        assertEquals("main.s", FxToolkit.call(() -> editor(window).getName()));
        assertEquals(3, FxToolkit.call(session::getSession).files().size());
        assertEquals("slow.s", FxToolkit.call(() -> tabs.getMainEditor().orElseThrow().getName()));
    }

    private static List<String> names(final MainWindow window) {
        return window.controller().getEditorTabs().getEditors().stream().map(EditorView::getName).toList();
    }
}
