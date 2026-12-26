package name.ulbricht.dlx.ui.view.main;

import java.io.File;
import java.io.IOException;
import java.lang.module.ModuleDescriptor.Version;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tooltip;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Subscription;
import name.ulbricht.dlx.asm.compiler.CompiledProgram;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.DlxApp;
import name.ulbricht.dlx.ui.event.TextPositionEvent;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.Theme;
import name.ulbricht.dlx.ui.scene.ThemeManager;
import name.ulbricht.dlx.ui.scene.control.Alerts;
import name.ulbricht.dlx.ui.stage.Stages;
import name.ulbricht.dlx.ui.util.FormatUtil;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.console.ConsoleView;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;
import name.ulbricht.dlx.ui.view.log.LogView;
import name.ulbricht.dlx.ui.view.memory.MemoryView;
import name.ulbricht.dlx.ui.view.outline.OutlineView;
import name.ulbricht.dlx.ui.view.pipeline.PipelineView;
import name.ulbricht.dlx.ui.view.preferences.PreferencesView;
import name.ulbricht.dlx.ui.view.problems.ProblemsView;
import name.ulbricht.dlx.ui.view.problems.SourceOrigin;
import name.ulbricht.dlx.ui.view.reference.ReferenceView;
import name.ulbricht.dlx.ui.view.registers.RegistersView;
import name.ulbricht.dlx.ui.workspace.OpenBuffers;

/// Controller for the main application view.
public final class MainController {

    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper();

    @FXML
    private Parent mainRoot;

    @FXML
    private UserPreferences userPreferences;
    @FXML
    private FileChooser openFileChooser;
    @FXML
    private FileChooser saveFileChooser;
    @FXML
    private MainViewModel viewModel;
    @FXML
    private RunService runService;

    @FXML
    private Menu openRecentMenu;

    @FXML
    private TabPane primarySideBarTabPane;
    @FXML
    private TabPane editorsTabPane;
    @FXML
    private TabPane secondarySideBarTabPane;
    @FXML
    private TabPane panelTabPane;

    @FXML
    private Label statusLabel;
    @FXML
    private Label cyclesLabel;
    @FXML
    private Label programCounterLabel;
    @FXML
    private Label editPositionLabel;

    private Window window;
    private Subscription colorSchemeSubscription = Subscription.EMPTY;
    private Subscription focusSubscription = Subscription.EMPTY;

    private final ReadOnlyBooleanWrapper canSave = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canSaveAs = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canUndo = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canRedo = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canCut = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canCopy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canPaste = new ReadOnlyBooleanWrapper();

    private final ReadOnlyBooleanWrapper canCompile = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canLoad = new ReadOnlyBooleanWrapper();

    private final ReadOnlyBooleanWrapper canRun = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canPause = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canReset = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canStop = new ReadOnlyBooleanWrapper();

    private final ReadOnlyObjectWrapper<EditorView> activeEditorView = new ReadOnlyObjectWrapper<>();
    private final ObservableList<SourceOrigin> sourceOrigins = FXCollections.observableArrayList();
    private final OpenBuffers openBuffers = new OpenBuffers();
    // LinkedHashMap so rebuildSourceOrigins iterates editors in attach order;
    // this keeps the Problems-view group order stable across rebuilds.
    private final Map<EditorViewModel, Subscription> includedOriginsSubscriptions = new LinkedHashMap<>();

    /// Creates a new main controller instance.
    public MainController() {
    }

    ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    Parent getRoot() {
        return this.mainRoot;
    }

    @FXML
    private void initialize() {
        configureFileChoosers();
        updateOpenRecentMenu();

        // Prevent closing the last tab
        this.primarySideBarTabPane.getTabs().subscribe(() -> toggleTabClosingPolicy(this.primarySideBarTabPane));
        this.secondarySideBarTabPane.getTabs().subscribe(() -> toggleTabClosingPolicy(this.secondarySideBarTabPane));
        this.panelTabPane.getTabs().subscribe(() -> toggleTabClosingPolicy(this.panelTabPane));

        // React on changes of the active editor
        this.activeEditorView.subscribe(this::activeEditorChanged);

        // Bind the selected editor tab to the active editor view property
        this.activeEditorView.bind(this.editorsTabPane.getSelectionModel().selectedItemProperty()
                .map(tab -> tab.getUserData() instanceof final EditorView editorView ? editorView : null));

        // Sync source origins list with editor tabs
        syncSourceOrigins();
        this.editorsTabPane.getTabs().addListener(
                (ListChangeListener<Tab>) this::editorTabsChanged);

        configureBuildActions();
        configureProcessorActions();
        configureStatusBar();
        this.runService.setOnFailed(_ -> Alerts.error(this.window, Messages.getString("main.run.error")
                .formatted(this.runService.getException().getMessage())).showAndWait());

        openDefaultViews();
    }

    private static void toggleTabClosingPolicy(final TabPane tabPane) {
        tabPane.setTabClosingPolicy(
                tabPane.getTabs().size() > 1 ? TabPane.TabClosingPolicy.SELECTED_TAB
                        : TabPane.TabClosingPolicy.UNAVAILABLE);
    }

    private void configureFileChoosers() {
        // Set initial directory from preference
        updateFileChooserDirectories();
        this.userPreferences.addPreferenceChangeListener(UserPreferences.RECENT_DIRECTORY_PROPERTY,
                _ -> Platform.runLater(this::updateFileChooserDirectories));
        this.userPreferences.addPreferenceChangeListener(UserPreferences.RECENT_FILES_PROPERTY,
                _ -> Platform.runLater(this::updateOpenRecentMenu));
        this.userPreferences.addPreferenceChangeListener(UserPreferences.THEME_PROPERTY,
                (final Theme theme) -> Platform.runLater(() -> themeUpdated(theme)));

        // Set the extension filters for the file choosers
        final var extensionFilters = List.of(
                createExtensionFilter("main.fileChooser.extension.asm", SourceFile.FILE_EXTENSIONS),
                createExtensionFilter("main.fileChooser.extension.all", List.of(".*")));
        this.openFileChooser.getExtensionFilters().addAll(extensionFilters);
        this.saveFileChooser.getExtensionFilters().addAll(extensionFilters);
    }

    private void updateFileChooserDirectories() {
        final var dir = this.userPreferences.getRecentDirectory().toFile();
        this.openFileChooser.setInitialDirectory(dir);
        this.saveFileChooser.setInitialDirectory(dir);
    }

    private static FileChooser.ExtensionFilter createExtensionFilter(final String key, final List<String> extensions) {
        return new FileChooser.ExtensionFilter(Messages.getString(key),
                extensions.stream().map(ext -> "*" + ext).toList());
    }

    private void updateOpenRecentMenu() {
        final var files = this.userPreferences.getRecentFiles();
        this.openRecentMenu.setDisable(files.isEmpty());
        // Remove all items that have a Path object as user data
        this.openRecentMenu.getItems().removeIf(item -> item.getUserData() instanceof Path);
        // Add menu items for the recent files
        this.openRecentMenu.getItems().addAll(0,
                files.stream()
                        .map(file -> {
                            final var item = new MenuItem(file.toString());
                            // An underscore is part of the file name
                            item.setMnemonicParsing(false);
                            item.setUserData(file);
                            item.setOnAction(this::handleOpenRecent);
                            return item;
                        })
                        .toList());
    }

    private void configureBuildActions() {
        // Compile needs open editor
        this.canCompile.bind(this.editorsTabPane.getSelectionModel().selectedItemProperty().isNotNull());

        // Load needs compile and idle processor
        this.canLoad.bind(this.canCompile.and(this.runService.runningProperty().not()));
    }

    private void configureProcessorActions() {
        final var idle = this.runService.runningProperty().not();
        final var programLoaded = this.viewModel.programIdProperty().isNotNull();
        final var notHalted = this.viewModel.haltedProperty().not();

        // Run/Step need a loaded program, idle service, and non-halted CPU
        this.canRun.bind(programLoaded.and(idle).and(notHalted));

        // Pause/Stop need a running service
        this.canPause.bind(this.runService.runningProperty());
        this.canStop.bind(this.runService.runningProperty());

        // Reset needs an idle service
        this.canReset.bind(idle);
    }

    private void configureStatusBar() {
        this.runService.stateProperty().subscribe(state -> {
            final String text;
            final boolean running;
            switch (state) {
                case SCHEDULED, RUNNING -> {
                    text = Messages.getString("main.status.running");
                    running = true;
                }
                default -> {
                    text = Messages.getString("main.status.idle");
                    running = false;
                }
            }
            this.statusLabel.setText(text);
            this.statusLabel.pseudoClassStateChanged(PseudoClass.getPseudoClass("running"), running);
        });

        this.viewModel.cyclesProperty().subscribe(
                cycles -> this.cyclesLabel.setText(
                        Messages.getString("main.cycles.pattern").formatted(FormatUtil.decimal(cycles.longValue()))));

        this.viewModel.programCounterProperty().subscribe(
                programCounter -> this.programCounterLabel
                        .setText(Messages.getString("main.programCounter.pattern")
                                .formatted(FormatUtil.hexadecimal(programCounter.intValue()))));
    }

    /// Handles the window shown event.
    ///
    /// @param event the window event
    void windowShown(final WindowEvent event) {
        this.window = (Window) event.getSource();

        // Apply the current theme
        themeUpdated(this.userPreferences.getTheme());
        this.colorSchemeSubscription = this.window.getScene().getPreferences().colorSchemeProperty()
                .subscribe(this::colorSchemeChanged);

        // Other programs change files while they are in use, not this window
        this.focusSubscription = this.window.focusedProperty().subscribe(focused -> {
            if (focused.booleanValue()) {
                checkFiles();
            }
        });

        // Open a new editor and focus it
        Platform.runLater(() -> {
            openNewEditor();
            getActiveEditorView().ifPresent(EditorView::requestFocus);
        });
    }

    private void themeUpdated(final Theme theme) {
        ThemeManager.applyTheme(this.window.getScene(), theme);
    }

    /// Called for a new theme and, with the automatic theme, for a change of the system.
    private void colorSchemeChanged() {
        ThemeManager.applyStylesheet(this.window.getScene());
        getAllEditorViews().forEach(EditorView::refreshSyntaxHighlighting);
    }

    /// Looks whether other programs changed the files of the open editors.
    void checkFiles() {
        getAllEditorViews().forEach(editorView -> editorView.getViewModel().checkFile());
    }

    /// Handles the window close request event.
    ///
    /// @param event the window event
    void windowCloseRequest(final WindowEvent event) {
        if (!canCloseWindow()) {
            event.consume();
        }
    }

    void windowHiding(final WindowEvent event) {
        this.colorSchemeSubscription.unsubscribe();
        this.focusSubscription.unsubscribe();
        if (event.getSource() instanceof final Stage stage) {
            this.userPreferences.putStageState(MainView.STAGE_ID, Stages.getStageState(stage));
        }
    }

    private boolean canCloseWindow() {
        // Check if the processor is idle
        if (this.runService.isRunning()) {
            Alerts.info(this.window, Messages.getString("main.exit.running"))
                    .showAndWait();
            return false;
        }

        // Verify that all editor views are either not dirty or the user confirmed to
        // save/discard changes
        return getAllEditorViews().stream().map(this::confirmSaveIfDirty).allMatch(Boolean.TRUE::equals);
    }

    /// {@return a read-only property indicating whether the active editor can
    /// be saved}
    public ReadOnlyBooleanProperty canSaveProperty() {
        return this.canSave.getReadOnlyProperty();
    }

    /// {@return whether the active editor can be saved}
    public boolean isCanSave() {
        return this.canSave.get();
    }

    /// {@return a read-only property indicating whether the active editor can
    /// be saved under another name}
    public ReadOnlyBooleanProperty canSaveAsProperty() {
        return this.canSaveAs.getReadOnlyProperty();
    }

    /// {@return whether the active editor can be saved under another name}
    public boolean isCanSaveAs() {
        return this.canSaveAs.get();
    }

    /// {@return a read-only property indicating whether undo is available}
    public ReadOnlyBooleanProperty canUndoProperty() {
        return this.canUndo.getReadOnlyProperty();
    }

    /// {@return whether undo is available}
    public boolean isCanUndo() {
        return this.canUndo.get();
    }

    /// {@return a read-only property indicating whether redo is available}
    public ReadOnlyBooleanProperty canRedoProperty() {
        return this.canRedo.getReadOnlyProperty();
    }

    /// {@return whether redo is available}
    public boolean isCanRedo() {
        return this.canRedo.get();
    }

    /// {@return a read-only property indicating whether cut is available}
    public ReadOnlyBooleanProperty canCutProperty() {
        return this.canCut.getReadOnlyProperty();
    }

    /// {@return whether cut is available}
    public boolean isCanCut() {
        return this.canCut.get();
    }

    /// {@return a read-only property indicating whether copy is available}
    public ReadOnlyBooleanProperty canCopyProperty() {
        return this.canCopy.getReadOnlyProperty();
    }

    /// {@return whether copy is available}
    public boolean isCanCopy() {
        return this.canCopy.get();
    }

    /// {@return a read-only property indicating whether paste is available}
    public ReadOnlyBooleanProperty canPasteProperty() {
        return this.canPaste.getReadOnlyProperty();
    }

    /// {@return whether paste is available}
    public boolean isCanPaste() {
        return this.canPaste.get();
    }

    /// {@return a read-only property indicating whether compile is available}
    public ReadOnlyBooleanProperty canCompileProperty() {
        return this.canCompile.getReadOnlyProperty();
    }

    /// {@return whether compile is available}
    public boolean isCanCompile() {
        return this.canCompile.get();
    }

    /// {@return a read-only property indicating whether load is available}
    public ReadOnlyBooleanProperty canLoadProperty() {
        return this.canLoad.getReadOnlyProperty();
    }

    /// {@return whether load is available}
    public boolean isCanLoad() {
        return this.canLoad.get();
    }

    /// {@return a read-only property indicating whether run is available}
    public ReadOnlyBooleanProperty canRunProperty() {
        return this.canRun.getReadOnlyProperty();
    }

    /// {@return whether run is available}
    public boolean isCanRun() {
        return this.canRun.get();
    }

    /// {@return a read-only property indicating whether pause is available}
    public ReadOnlyBooleanProperty canPauseProperty() {
        return this.canPause.getReadOnlyProperty();
    }

    /// {@return whether pause is available}
    public boolean isCanPause() {
        return this.canPause.get();
    }

    /// {@return a read-only property indicating whether stop is available}
    public ReadOnlyBooleanProperty canStopProperty() {
        return this.canStop.getReadOnlyProperty();
    }

    /// {@return whether stop is available}
    public boolean isCanStop() {
        return this.canStop.get();
    }

    /// {@return a read-only property indicating whether reset is available}
    public ReadOnlyBooleanProperty canResetProperty() {
        return this.canReset.getReadOnlyProperty();
    }

    /// {@return whether reset is available}
    public boolean isCanReset() {
        return this.canReset.get();
    }

    @FXML
    private void handleNew() {
        openNewEditor();
    }

    @FXML
    private void handleOpen() {
        chooseOpenFile().ifPresent(this::openEditor);
    }

    private void handleOpenRecent(final ActionEvent event) {
        if (event.getSource() instanceof final MenuItem menuItem && menuItem.getUserData() instanceof final Path file) {
            openEditor(file);
        }
    }

    @FXML
    private void handleClearRecent() {
        this.userPreferences.clearRecentFiles();
    }

    @FXML
    private void handleSave() {
        getActiveEditorView().ifPresent(this::saveEditor);
    }

    @FXML
    private void handleSaveAs() {
        getActiveEditorView().ifPresent(this::saveEditorAs);
    }

    @FXML
    private void handlePreferences() {
        PreferencesView.dialog(this.window).showAndWait();
    }

    @FXML
    private void handleExit() {
        if (this.window instanceof final Stage stage) {
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST));
        }
    }

    @FXML
    private void handleUndo() {
        getActiveEditorView().ifPresent(EditorView::undo);
    }

    @FXML
    private void handleRedo() {
        getActiveEditorView().ifPresent(EditorView::redo);
    }

    @FXML
    private void handleCut() {
        getActiveEditorView().ifPresent(EditorView::cut);
    }

    @FXML
    private void handleCopy() {
        getActiveEditorView().ifPresent(EditorView::copy);
    }

    @FXML
    private void handlePaste() {
        getActiveEditorView().ifPresent(EditorView::paste);
    }

    @FXML
    private void handleShowOutline() {
        showView(OutlineView.class, this::createOutlineView);
    }

    @FXML
    private void handleShowReference() {
        showView(ReferenceView.class, ReferenceView::load);
    }

    @FXML
    private void handleShowRegisters() {
        showView(RegistersView.class, this::createRegistersView);
    }

    @FXML
    private void handleShowMemory() {
        showView(MemoryView.class, this::createMemoryView);
    }

    @FXML
    private void handleShowPipeline() {
        showView(PipelineView.class, this::createPipelineView);
    }

    @FXML
    private void handleShowProblems() {
        showView(ProblemsView.class, this::createProblemsView);
    }

    @FXML
    private void handleShowLog() {
        showView(LogView.class, LogView::load);
    }

    @FXML
    private void handleShowConsole() {
        showView(ConsoleView.class, ConsoleView::load);
    }

    @FXML
    private void handleCompile() {
        if (isCanCompile()) {
            compile();
        }
    }

    @FXML
    private void handleCompileAndLoad() {
        if (isCanLoad()) {
            compile().ifPresent(this::load);
        }
    }

    @FXML
    private void handleRun() {
        if (isCanRun()) {
            run(false);
        }
    }

    @FXML
    private void handlePause() {
        if (isCanPause()) {
            this.runService.cancel();
        }
    }

    @FXML
    private void handleStep() {
        if (isCanRun()) {
            run(true);
        }
    }

    @FXML
    private void handleStop() {
        if (isCanStop()) {
            this.runService.cancel();
            this.viewModel.reset();
        }
    }

    @FXML
    private void handleReset() {
        if (isCanReset()) {
            this.viewModel.reset();
        }
    }

    @FXML
    private void handleAbout() {
        final var applicationVersion = DlxApp.class.getModule().getDescriptor().version().map(Version::toString)
                .orElse("");
        final var javaVersion = System.getProperty("java.version");
        final var javafxVersion = System.getProperty("javafx.runtime.version");
        final var os = System.getProperty("os.name") + " " + System.getProperty("os.version");

        final var msg = Messages.getString("main.about.message").formatted(applicationVersion,
                javaVersion, javafxVersion, os);

        final var alert = Alerts.info(this.window, msg);
        alert.setTitle(Messages.getString("main.about.title"));
        alert.setHeaderText(Messages.getString("main.about.header"));
        alert.showAndWait();
    }

    private void openDefaultViews() {
        showView(ReferenceView.class, ReferenceView::load);
        showView(OutlineView.class, this::createOutlineView);
        showView(PipelineView.class, this::createPipelineView);
        showView(RegistersView.class, this::createRegistersView);
        showView(MemoryView.class, this::createMemoryView);
        showView(ProblemsView.class, this::createProblemsView);
        showView(LogView.class, LogView::load);
        showView(ConsoleView.class, ConsoleView::load);
    }

    private OutlineView createOutlineView() {
        final var view = OutlineView.load(this.activeEditorView.getReadOnlyProperty());
        view.setOnTextPosition(this::showTextPosition);
        return view;
    }

    private ProblemsView createProblemsView() {
        final var view = ProblemsView.load(this.sourceOrigins);
        view.setOnTextPosition(this::showTextPosition);
        return view;
    }

    private RegistersView createRegistersView() {
        return RegistersView.load(this.viewModel.processorProperty());
    }

    private MemoryView createMemoryView() {
        return MemoryView.load(this.viewModel.processorProperty());
    }

    private PipelineView createPipelineView() {
        return PipelineView.load(this.viewModel.processorProperty());
    }

    private void showView(final Class<? extends View<?, ?>> viewClass,
            final Supplier<? extends View<?, ?>> viewSupplier) {
        // Try to find the view in any of the view tab panes
        for (final var tabPane : List.of(this.primarySideBarTabPane, this.secondarySideBarTabPane, this.panelTabPane)) {
            for (final var tab : tabPane.getTabs()) {
                final var userData = tab.getUserData();
                if (viewClass.isInstance(userData)) {
                    tabPane.getSelectionModel().select(tab);
                    return;
                }
            }
        }

        // Create and show the view
        final var view = viewSupplier.get();
        final var tab = createViewTab(view);
        final var tabPane = switch (view) {
            case OutlineView _, ReferenceView _ -> this.primarySideBarTabPane;
            case RegistersView _, MemoryView _, PipelineView _ -> this.secondarySideBarTabPane;
            case ProblemsView _, LogView _, ConsoleView _ -> this.panelTabPane;
            default -> this.primarySideBarTabPane;
        };
        tabPane.getTabs().add(tab);
        tabPane.getSelectionModel().select(tab);
    }

    private Tab createViewTab(final View<?, ?> view) {
        final var tab = new Tab();
        tab.setUserData(view);
        tab.setContent(view.getRoot());
        tab.setOnCloseRequest(this::viewCloseRequest);

        tab.textProperty().bind(view.titleProperty());

        final var tooltip = new Tooltip();
        tooltip.textProperty().bind(view.descriptionProperty());
        tab.setTooltip(tooltip);

        return tab;
    }

    private void viewCloseRequest(final Event event) {
        if (event.getSource() instanceof final Tab tab && tab.getUserData() instanceof final View<?, ?> view) {
            view.dispose();
        }
    }

    private void openNewEditor() {
        addEditorTab(EditorView.load(this.openBuffers));
    }

    private void openEditor(final Path file) {
        // If the file is already open, select its tab instead of opening a new one
        findEditorTab(file).ifPresentOrElse(tab -> {
            this.editorsTabPane.getSelectionModel().select(tab);
            this.userPreferences.addRecentFile(file);
        }, () -> {
            try {
                addEditorTab(EditorView.load(file, this.openBuffers));
                this.userPreferences.addRecentFile(file);
            } catch (final IOException ex) {
                if (Files.notExists(file)) {
                    this.userPreferences.removeRecentFile(file);
                }
                Alerts.error(this.window, Messages.getString("main.open.error").formatted(ex.getMessage()))
                        .showAndWait();
            }
        });
    }

    private Optional<Tab> findEditorTab(final Path file) {
        final var canonical = SourceFile.canonicalPath(file);
        return this.editorsTabPane.getTabs().stream()
                .filter(tab -> getEditorView(tab)
                        .flatMap(view -> view.getViewModel().path())
                        .map(SourceFile::canonicalPath)
                        .filter(canonical::equals)
                        .isPresent())
                .findFirst();
    }

    private void addEditorTab(final EditorView editorView) {
        final var tab = createViewTab(editorView);

        tab.setOnCloseRequest(event -> {
            if (!confirmSaveIfDirty(editorView)) {
                event.consume();
            }
        });
        tab.setOnClosed(_ -> editorView.dispose());

        this.editorsTabPane.getTabs().add(tab);
        this.editorsTabPane.getSelectionModel().select(tab);
    }

    private void activeEditorChanged(final EditorView newEditorView) {
        updateTitleBinding(newEditorView);
        updateCanSaveBinding(newEditorView);
        updateEditBindings(newEditorView);

        updateEditPositionBinding(newEditorView);
    }

    private void updateTitleBinding(final EditorView newEditorView) {
        // Unbind from the old editor
        this.title.unbind();
        this.title.set(Messages.getString("main.title"));

        // Bind to new editor
        if (newEditorView != null) {
            this.title.bind(newEditorView.nameProperty()
                    .map(name -> Messages.getString("main.titlePattern").formatted(name)));
        }
    }

    private void updateCanSaveBinding(final EditorView newEditorView) {
        this.canSave.unbind();
        this.canSave.set(false);
        this.canSaveAs.set(newEditorView != null);
        if (newEditorView != null) {
            this.canSave.bind(newEditorView.getViewModel().dirtyProperty());
        }
    }

    private void updateEditBindings(final EditorView newEditorView) {
        this.canUndo.unbind();
        this.canUndo.set(false);
        this.canRedo.unbind();
        this.canRedo.set(false);
        this.canCut.unbind();
        this.canCut.set(false);
        this.canCopy.unbind();
        this.canCopy.set(false);
        this.canPaste.set(newEditorView != null);

        if (newEditorView != null) {
            this.canUndo.bind(newEditorView.undoableProperty());
            this.canRedo.bind(newEditorView.redoableProperty());
            this.canCut.bind(newEditorView.hasSelectionProperty());
            this.canCopy.bind(newEditorView.hasSelectionProperty());
        }
    }

    private void updateEditPositionBinding(final EditorView newEditorView) {
        // Unbind from the old editor
        this.editPositionLabel.textProperty().unbind();
        this.editPositionLabel.setText("");
        // Bind to new editor
        if (newEditorView != null) {
            this.editPositionLabel.textProperty().bind(newEditorView.editPositionProperty()
                    .map(pos -> Messages.getString("main.editPosition.pattern").formatted(
                            Integer.valueOf(pos.displayLine()),
                            Integer.valueOf(pos.displayColumn()))));
        }
    }

    private List<EditorView> getAllEditorViews() {
        return this.editorsTabPane.getTabs().stream()
                .map(MainController::getEditorView)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .toList();
    }

    private static Optional<EditorView> getEditorView(final Tab tab) {
        if (tab != null && tab.getUserData() instanceof final EditorView editorView) {
            return Optional.of(editorView);
        }
        return Optional.empty();
    }

    private Optional<EditorView> getActiveEditorView() {
        return Optional.ofNullable(this.activeEditorView.get());
    }

    private void showTextPosition(final TextPositionEvent event) {
        final var sourceId = event.getSourceId();
        final var existingTab = findEditorTabBySourceId(sourceId);
        if (existingTab.isPresent()) {
            this.editorsTabPane.getSelectionModel().select(existingTab.get());
            getEditorView(existingTab.get()).ifPresent(
                    editorView -> editorView.showEditPosition(event.getTextPosition()));
            return;
        }

        // No open tab carries this sourceId directly. If it corresponds to a
        // virtual origin (a file included from a master), open or focus that
        // file's tab and navigate to the same position.
        findVirtualOriginPath(sourceId).ifPresent(path -> {
            openEditor(path);
            findEditorTab(path).flatMap(MainController::getEditorView).ifPresent(
                    editorView -> editorView.showEditPosition(event.getTextPosition()));
        });
    }

    private Optional<Path> findVirtualOriginPath(final UUID sourceId) {
        return this.sourceOrigins.stream()
                .filter(origin -> sourceId.equals(origin.id()))
                .findFirst()
                .flatMap(SourceOrigin::path);
    }

    private Optional<Tab> findEditorTabBySourceId(final UUID sourceId) {
        return this.editorsTabPane.getTabs().stream()
                .filter(tab -> getEditorView(tab)
                        .map(view -> Boolean.valueOf(sourceId.equals(view.getViewModel().id())))
                        .orElse(Boolean.FALSE).booleanValue())
                .findFirst();
    }

    private void syncSourceOrigins() {
        this.editorsTabPane.getTabs().stream()
                .map(MainController::getEditorView)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .map(EditorView::getViewModel)
                .forEach(this::attachEditor);
    }

    private void editorTabsChanged(final ListChangeListener.Change<? extends Tab> change) {
        while (change.next()) {
            if (change.wasRemoved()) {
                for (final var tab : change.getRemoved()) {
                    getEditorView(tab).ifPresent(view -> detachEditor(view.getViewModel()));
                }
            }
            if (change.wasAdded()) {
                for (final var tab : change.getAddedSubList()) {
                    getEditorView(tab).ifPresent(view -> attachEditor(view.getViewModel()));
                }
            }
        }
    }

    /// Registers an editor as a source origin (itself plus any currently
    /// resolved included files) and subscribes to future include changes so
    /// newly resolved files appear in the problems view and removed ones
    /// disappear. Also registers the editor with [#openBuffers] so its live
    /// source is visible to other editors' include resolution.
    private void attachEditor(final EditorViewModel editor) {
        if (this.includedOriginsSubscriptions.containsKey(editor)) {
            return;
        }
        this.openBuffers.add(editor);
        // Rebuild whenever an editor's include list changes (relink) or its
        // file path changes (Save As): the problems are grouped by file.
        final var includedSubscription = editor.includedOriginsProperty().subscribe(this::rebuildSourceOrigins);
        final var fileSubscription = editor.fileProperty().subscribe(this::rebuildSourceOrigins);
        this.includedOriginsSubscriptions.put(editor, includedSubscription.and(fileSubscription));
        rebuildSourceOrigins();
    }

    /// Reverses [#attachEditor].
    private void detachEditor(final EditorViewModel editor) {
        final var subscription = this.includedOriginsSubscriptions.remove(editor);
        if (subscription != null) {
            subscription.unsubscribe();
        }
        this.openBuffers.remove(editor);
        rebuildSourceOrigins();
    }

    /// Rebuilds [#sourceOrigins] from every attached editor's current state: first
    /// the editors, then the files they include. Called on every editor attach/detach
    /// and whenever any editor's file or includedOrigins list invalidates. The problems
    /// view combines the origins of the same file.
    private void rebuildSourceOrigins() {
        final var editors = this.includedOriginsSubscriptions.keySet();
        final var snapshot = new ArrayList<SourceOrigin>(editors);
        editors.forEach(editor -> snapshot.addAll(editor.includedOriginsProperty().get()));
        this.sourceOrigins.setAll(snapshot);
    }

    /// Checks if the editor is dirty and, if so, asks the user whether to save.
    /// Returns `true` if the caller may proceed (saved or discarded), `false` if the
    /// user cancelled.
    private boolean confirmSaveIfDirty(final EditorView editor) {
        if (!editor.getViewModel().isDirty()) {
            return true;
        }

        final var message = Messages.getString("main.save.confirm").formatted(editor.getName());

        final var result = Alerts.confirmation(this.window, message).showAndWait().orElse(ButtonType.CANCEL);
        if (result == ButtonType.CANCEL) {
            return false;
        }
        if (result == ButtonType.NO) {
            return true;
        }
        return saveEditor(editor);
    }

    /// Saves the editor. If the editor has no file yet, prompts for a file name.
    ///
    /// @return `true` if the file was saved, `false` if the user cancelled or an
    ///         error occurred
    private boolean saveEditor(final EditorView editor) {
        final var file = editor.getViewModel().getFile();
        if (file == null) {
            return saveEditorAs(editor);
        }
        return saveEditorToFile(editor, file);
    }

    /// Prompts for a file name and saves the editor.
    ///
    /// @return `true` if the file was saved, `false` if the user cancelled or an
    ///         error occurred
    private boolean saveEditorAs(final EditorView editor) {
        return chooseSaveFile().map(file -> Boolean.valueOf(saveEditorAs(editor, file))).orElse(Boolean.FALSE)
                .booleanValue();
    }

    /// Saves the editor to the given file unless another editor has this file open:
    /// saving that editor later would overwrite the file with its older text.
    ///
    /// @return `true` if the file was saved
    boolean saveEditorAs(final EditorView editor, final Path file) {
        if (findEditorTab(file).flatMap(MainController::getEditorView).filter(other -> other != editor).isPresent()) {
            Alerts.error(this.window, Messages.getString("main.save.alreadyOpen").formatted(file)).showAndWait();
            return false;
        }
        if (!saveEditorToFile(editor, file)) {
            return false;
        }
        this.userPreferences.addRecentFile(file);
        return true;
    }

    private boolean saveEditorToFile(final EditorView editor, final Path file) {
        final var editorViewModel = editor.getViewModel();
        if (editorViewModel.overwritesForeignChanges(file) && !confirmSave("main.save.changedOnDisk", editor)
                || editorViewModel.unifiesLineEnds(file) && !confirmSave("main.save.mixedLineEnds", editor)) {
            return false;
        }
        try {
            editorViewModel.saveFile(file);
            return true;
        } catch (final IOException ex) {
            Alerts.error(this.window, Messages.getString("main.save.error").formatted(ex.getMessage())).showAndWait();
            return false;
        }
    }

    /// Asks whether to save an editor although something in its file gets lost.
    private boolean confirmSave(final String key, final EditorView editor) {
        final var message = Messages.getString(key).formatted(editor.getName());
        return Alerts.warning(this.window, message, Messages.getString("main.save.anyway")).showAndWait()
                .filter(button -> button.getButtonData() == ButtonData.OK_DONE).isPresent();
    }

    private Optional<Path> chooseOpenFile() {
        final var selectedFile = Optional.ofNullable(this.openFileChooser.showOpenDialog(this.window))
                .map(File::toPath);

        selectedFile.ifPresent(file -> this.userPreferences.putMostRecentlyUsedDirectory(file.getParent()));

        return selectedFile;
    }

    private Optional<Path> chooseSaveFile() {
        final var selectedFile = Optional.ofNullable(this.saveFileChooser.showSaveDialog(this.window))
                .map(File::toPath);

        selectedFile.ifPresent(file -> this.userPreferences.putMostRecentlyUsedDirectory(file.getParent()));

        return selectedFile;
    }

    private Optional<CompiledProgram> compile() {
        return getActiveEditorView().map(editorView -> {
            if (editorView.getViewModel().compile()) {
                return editorView.getViewModel().getCompiledProgram();
            }

            Alerts.error(this.window, Messages.getString("main.compile.error")).showAndWait();
            return null;
        });
    }

    private void load(final CompiledProgram program) {
        this.runService.reset();
        if (!this.viewModel.loadProgram(program)) {
            Alerts.error(this.window, Messages.getString("main.load.error")).showAndWait();
        }
    }

    private void run(final boolean debug) {
        this.runService.reset();
        this.runService.setDebug(debug);
        this.runService.start();
    }
}
