package name.ulbricht.dlx.ui.view.main;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import name.ulbricht.dlx.ui.FxToolkit;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.Views;

/// Operates the main view in tests the way a user would, but without opening a window.
final class MainWindow {

    private static final double WIDTH = 1280;
    private static final double HEIGHT = 800;

    private final MainController controller;
    private final Scene scene;

    /// Loads the main view and opens the given program from the recent files.
    MainWindow(final Path program) throws Exception {
        ViewServices.userPreferences().addRecentFile(program.toAbsolutePath());
        this.controller = FxToolkit.call(() -> Views.loadController(MainView.class));
        this.scene = FxToolkit.call(() -> {
            final var newScene = new Scene(this.controller.getRoot(), WIDTH, HEIGHT);
            // The split panes get their children with their skins, which CSS creates
            newScene.getRoot().applyCss();
            newScene.getRoot().layout();
            return newScene;
        });
        FxToolkit.run(() -> recentFile().fire());
    }

    /// {@return the menu item of the most recent file}
    MenuItem recentFile() {
        return menuItems().filter(item -> item.getUserData() instanceof Path).findFirst().orElseThrow();
    }

    MainController controller() {
        return this.controller;
    }

    Scene scene() {
        return this.scene;
    }

    /// Fires the menu item with the text of the given key.
    void fire(final String key) throws Exception {
        FxToolkit.run(() -> menuItem(key).fire());
    }

    /// {@return whether the menu item with the text of the given key is enabled}
    boolean isEnabled(final String key) throws Exception {
        return FxToolkit.call(() -> Boolean.valueOf(!menuItem(key).isDisable())).booleanValue();
    }

    MenuItem menuItem(final String key) {
        final var text = Messages.getString(key);
        // A menu can have the same text as one of its items
        return menuItems().filter(item -> !(item instanceof Menu) && text.equals(item.getText()))
                .findFirst().orElseThrow();
    }

    /// {@return all items of the menu bar, including those of submenus}
    private Stream<MenuItem> menuItems() {
        final var menuBar = (MenuBar) this.scene.getRoot().lookup(".menu-bar");
        return menuBar.getMenus().stream().flatMap(MainWindow::flatten);
    }

    private static Stream<MenuItem> flatten(final MenuItem item) {
        return item instanceof final Menu menu
                ? Stream.concat(Stream.of(item), menu.getItems().stream().flatMap(MainWindow::flatten))
                : Stream.of(item);
    }

    /// {@return all tabs of all tab panes}
    Stream<Tab> tabs() {
        return tabPanes(this.scene.getRoot()).flatMap(tabs -> tabs.getTabs().stream());
    }

    private static Stream<TabPane> tabPanes(final Parent parent) {
        return parent.getChildrenUnmodifiable().stream().flatMap(child -> {
            final var self = child instanceof final TabPane tabs ? Stream.of(tabs) : Stream.<TabPane>empty();
            return child instanceof final Parent nested ? Stream.concat(self, tabPanes(nested)) : self;
        });
    }

    /// Waits until a condition is met on the application thread and the updates queued
    /// there until then are done.
    static void waitUntil(final Callable<Boolean> condition) throws Exception {
        final var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!FxToolkit.call(condition).booleanValue()) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("Condition was not met in time");
            }
            Thread.sleep(10);
        }
        FxToolkit.run(() -> { });
    }
}
