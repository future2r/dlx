package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import javafx.beans.value.ObservableValue;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import name.ulbricht.dlx.simulator.CPU;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.console.ConsoleView;
import name.ulbricht.dlx.ui.view.folder.FolderView;
import name.ulbricht.dlx.ui.view.log.LogView;
import name.ulbricht.dlx.ui.view.memory.MemoryView;
import name.ulbricht.dlx.ui.view.outline.OutlineView;
import name.ulbricht.dlx.ui.view.pipeline.PipelineView;
import name.ulbricht.dlx.ui.view.problems.ProblemsView;
import name.ulbricht.dlx.ui.view.reference.ReferenceView;
import name.ulbricht.dlx.ui.view.registers.RegistersView;
import name.ulbricht.dlx.ui.view.search.SearchView;

/// The views around the editors. Each one is created when it is shown for the first time or after
/// its tab was closed.
final class ToolViews {

    private final TabPane primarySideBar;
    private final TabPane secondarySideBar;
    private final TabPane panel;
    private final ObservableValue<Path> folder;
    private final EditorTabs editorTabs;
    private final ObservableValue<CPU> processor;

    /// Creates the management of the views.
    ///
    /// @param primarySideBar   the tab pane for the views of the program
    /// @param secondarySideBar the tab pane for the views of the processor
    /// @param panel            the tab pane for messages and results
    /// @param folder           the open folder
    /// @param editorTabs       the tabs with the source editors
    /// @param processor        the processor to show
    ToolViews(final TabPane primarySideBar, final TabPane secondarySideBar, final TabPane panel,
            final ObservableValue<Path> folder, final EditorTabs editorTabs, final ObservableValue<CPU> processor) {
        this.primarySideBar = requireNonNull(primarySideBar);
        this.secondarySideBar = requireNonNull(secondarySideBar);
        this.panel = requireNonNull(panel);
        this.folder = requireNonNull(folder);
        this.editorTabs = requireNonNull(editorTabs);
        this.processor = requireNonNull(processor);

        List.of(primarySideBar, secondarySideBar, panel)
                .forEach(tabPane -> tabPane.getTabs().subscribe(() -> keepLastTab(tabPane)));
    }

    private static void keepLastTab(final TabPane tabPane) {
        tabPane.setTabClosingPolicy(tabPane.getTabs().size() > 1 ? TabPane.TabClosingPolicy.SELECTED_TAB
                : TabPane.TabClosingPolicy.UNAVAILABLE);
    }

    /// Shows the views that are open after the start.
    void showDefaults() {
        if (this.folder.getValue() != null) {
            showFolder();
        }
        showReference();
        showOutline();
        showPipeline();
        showRegisters();
        showMemory();
        showProblems();
        showLog();
        showConsole();
    }

    void showFolder() {
        show(FolderView.class, this.primarySideBar, () -> {
            final var view = FolderView.load(this.folder, this.editorTabs.getFolderActions());
            view.setOnOpenFile(this.editorTabs::open);
            return view;
        });
    }

    /// Reads the open folder again, if its view is open.
    void refreshFolder() {
        findTab(FolderView.class, this.primarySideBar).map(tab -> (FolderView) tab.getUserData())
                .ifPresent(view -> view.getViewModel().refresh());
    }

    void showOutline() {
        show(OutlineView.class, this.primarySideBar, () -> {
            final var view = OutlineView.load(this.editorTabs.activeEditorProperty());
            view.setOnTextPosition(this.editorTabs::showTextPosition);
            return view;
        });
    }

    void showReference() {
        show(ReferenceView.class, this.primarySideBar, ReferenceView::load);
    }

    void showRegisters() {
        show(RegistersView.class, this.secondarySideBar, () -> RegistersView.load(this.processor));
    }

    void showMemory() {
        show(MemoryView.class, this.secondarySideBar, () -> MemoryView.load(this.processor));
    }

    void showPipeline() {
        show(PipelineView.class, this.secondarySideBar, () -> PipelineView.load(this.processor));
    }

    void showProblems() {
        show(ProblemsView.class, this.panel, () -> {
            final var view = ProblemsView.load(this.editorTabs.getSourceOrigins());
            view.setOnTextPosition(this.editorTabs::showTextPosition);
            view.setOnCreateFile(this.editorTabs::createAndOpen);
            return view;
        });
    }

    void showLog() {
        show(LogView.class, this.panel, LogView::load);
    }

    void showConsole() {
        show(ConsoleView.class, this.panel, ConsoleView::load);
    }

    SearchView showSearch() {
        return show(SearchView.class, this.panel, () -> {
            final var view = SearchView.load(this.folder, this.editorTabs::getOpenSources);
            view.setOnOpenMatch(this.editorTabs::showMatch);
            return view;
        });
    }

    /// Selects the tab of a view. If there is none, the view is created and added to the tab pane.
    private static <V extends View<?, ?>> V show(final Class<V> viewClass, final TabPane tabPane,
            final Supplier<V> factory) {
        final var existingTab = findTab(viewClass, tabPane);
        if (existingTab.isPresent()) {
            tabPane.getSelectionModel().select(existingTab.get());
            return viewClass.cast(existingTab.get().getUserData());
        }

        final var view = factory.get();
        final var tab = ViewTabs.create(view);
        tab.setOnCloseRequest(_ -> view.dispose());
        tabPane.getTabs().add(tab);
        tabPane.getSelectionModel().select(tab);
        return view;
    }

    private static Optional<Tab> findTab(final Class<?> viewClass, final TabPane tabPane) {
        return tabPane.getTabs().stream().filter(tab -> viewClass.isInstance(tab.getUserData())).findFirst();
    }
}
