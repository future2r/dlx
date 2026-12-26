package name.ulbricht.dlx.ui.view.main;

import java.io.File;
import java.lang.module.ModuleDescriptor.Version;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;
import javafx.util.Subscription;
import jfx.incubator.scene.control.richtext.CodeArea;
import name.ulbricht.dlx.asm.compiler.CompiledProgram;
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.io.ExampleFiles;
import name.ulbricht.dlx.ui.DlxApp;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.Theme;
import name.ulbricht.dlx.ui.scene.ThemeManager;
import name.ulbricht.dlx.ui.scene.control.Alerts;
import name.ulbricht.dlx.ui.scene.control.InputDialogs;
import name.ulbricht.dlx.ui.stage.Stages;
import name.ulbricht.dlx.ui.util.FormatUtil;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.console.ConsoleView;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.folder.FolderView;
import name.ulbricht.dlx.ui.view.log.LogView;
import name.ulbricht.dlx.ui.view.memory.MemoryView;
import name.ulbricht.dlx.ui.view.outline.OutlineView;
import name.ulbricht.dlx.ui.view.pipeline.PipelineView;
import name.ulbricht.dlx.ui.view.preferences.PreferencesView;
import name.ulbricht.dlx.ui.view.problems.ProblemsView;
import name.ulbricht.dlx.ui.view.problems.ProblemsViewModel;
import name.ulbricht.dlx.ui.view.quickopen.QuickOpenView;
import name.ulbricht.dlx.ui.view.reference.ReferenceView;
import name.ulbricht.dlx.ui.view.registers.RegistersView;
import name.ulbricht.dlx.ui.view.search.SearchView;
import name.ulbricht.dlx.ui.view.start.StartView;
import name.ulbricht.dlx.util.TextPosition;

/// Controller for the main application view.
public final class MainController {

    private static final Duration DISK_CHECK_INTERVAL = Duration.seconds(2);

    // The distance of a notch of the mouse wheel in pixels
    private static final double WHEEL_STEP = 40;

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
    private DirectoryChooser folderChooser;
    @FXML
    private MainViewModel viewModel;
    @FXML
    private RunService runService;

    @FXML
    private Menu openRecentMenu;

    @FXML
    private TabPane primarySideBarTabPane;
    @FXML
    private StackPane editorsPane;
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
    private Button problemsButton;
    @FXML
    private Button editPositionButton;
    @FXML
    private Label problemLabel;

    @FXML
    private CheckMenuItem mainProgramMenuItem;
    @FXML
    private Menu linesMenu;

    private Window window;
    // How far the wheel was turned with the shortcut key held, not yet enough for a step
    private double zoomDistance;
    private Subscription colorSchemeSubscription = Subscription.EMPTY;
    private Subscription focusSubscription = Subscription.EMPTY;
    // Unlike watching the folders, this does not keep other programs from renaming them
    private final Timeline diskCheck = new Timeline(new KeyFrame(DISK_CHECK_INTERVAL, _ -> checkDisk()));

    private final ReadOnlyBooleanWrapper canSave = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canSaveAs = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canCompare = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canUndo = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canRedo = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canCut = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canCopy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canPaste = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canFind = new ReadOnlyBooleanWrapper();

    private final ReadOnlyBooleanWrapper canCompile = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canLoad = new ReadOnlyBooleanWrapper();

    private final ReadOnlyBooleanWrapper canRun = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canPause = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canReset = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canStop = new ReadOnlyBooleanWrapper();

    private final ObjectProperty<Path> folder = new SimpleObjectProperty<>();
    private final ProblemsViewModel problems = new ProblemsViewModel();
    private EditorTabs editorTabs;
    private EditorSession editorSession;
    // The start page must not appear before the files of the last session
    private final BooleanProperty sessionRestored = new SimpleBooleanProperty();
    private StartView startView;

    /// Creates a new main controller instance.
    public MainController() {
    }

    ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    Parent getRoot() {
        return this.mainRoot;
    }

    EditorTabs getEditorTabs() {
        return this.editorTabs;
    }

    @FXML
    private void initialize() {
        this.editorTabs = new EditorTabs(this.editorsTabPane, this.openFileChooser, this.saveFileChooser,
                this.userPreferences, () -> this.window, this::refreshFolder);
        this.editorSession = new EditorSession(this.editorTabs,
                task -> Thread.ofPlatform().daemon().name("session-reader").start(task), ViewServices.uiExecutor());
        this.folder.set(this.userPreferences.getFolder().orElse(null));
        this.folder.subscribe(this.editorTabs::setBaseFolder);

        this.diskCheck.setCycleCount(Animation.INDEFINITE);
        configureStartView();
        observePreferences();
        updateOpenRecentMenu();

        // Prevent closing the last tab
        this.primarySideBarTabPane.getTabs().subscribe(() -> toggleTabClosingPolicy(this.primarySideBarTabPane));
        this.secondarySideBarTabPane.getTabs().subscribe(() -> toggleTabClosingPolicy(this.secondarySideBarTabPane));
        this.panelTabPane.getTabs().subscribe(() -> toggleTabClosingPolicy(this.panelTabPane));

        // React on changes of the active editor
        this.editorTabs.activeEditorProperty().subscribe(this::activeEditorChanged);

        configureBuildActions();
        configureProcessorActions();
        configureStatusBar();
        this.runService.setOnFailed(_ -> Alerts.error(this.window, Messages.getString("main.run.error")
                .formatted(this.runService.getException().getMessage())).showAndWait());

        openDefaultViews();

        // Elsewhere, such as in the find bar, these keys must not change the source
        this.mainRoot.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (!(event.getTarget() instanceof CodeArea) && this.linesMenu.getItems().stream()
                    .anyMatch(item -> item.getAccelerator().match(event))) {
                event.consume();
            }
        });
        configureZoom();
    }

    /// Besides the shortcuts of the menu, the font size follows the number pad, the plus sign of a
    /// keyboard that has it on the key of the equals sign, and the mouse wheel.
    private void configureZoom() {
        this.mainRoot.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.isShortcutDown() && !event.isAltDown()) {
                switch (event.getCode()) {
                    case EQUALS, ADD -> handleIncreaseFontSize();
                    case SUBTRACT -> handleDecreaseFontSize();
                    case NUMPAD0 -> handleResetFontSize();
                    default -> {
                        return;
                    }
                }
                event.consume();
            }
        });
        this.editorsTabPane.addEventFilter(ScrollEvent.SCROLL, event -> {
            if (event.isShortcutDown()) {
                event.consume();
                zoom(event);
            } else {
                this.zoomDistance = 0;
            }
        });
    }

    private void zoom(final ScrollEvent event) {
        // After the fingers have left a touchpad, it scrolls on
        if (event.isInertia()) {
            return;
        }
        // The other direction starts anew
        this.zoomDistance = event.getDeltaY() * this.zoomDistance < 0 ? event.getDeltaY()
                : this.zoomDistance + event.getDeltaY();
        if (Math.abs(this.zoomDistance) >= WHEEL_STEP) {
            changeFontSize((int) Math.signum(this.zoomDistance));
            this.zoomDistance = 0;
        }
    }

    private void changeFontSize(final int difference) {
        final var font = this.userPreferences.getEditorFont();
        this.userPreferences.putEditorFont(font.withSize(font.size() + difference));
    }

    private static void toggleTabClosingPolicy(final TabPane tabPane) {
        tabPane.setTabClosingPolicy(
                tabPane.getTabs().size() > 1 ? TabPane.TabClosingPolicy.SELECTED_TAB
                        : TabPane.TabClosingPolicy.UNAVAILABLE);
    }

    private void observePreferences() {
        this.userPreferences.addPreferenceChangeListener(UserPreferences.RECENT_FILES_PROPERTY,
                _ -> Platform.runLater(this::updateOpenRecentMenu));
        this.userPreferences.addPreferenceChangeListener(UserPreferences.THEME_PROPERTY,
                (final Theme theme) -> Platform.runLater(() -> themeUpdated(theme)));
        this.userPreferences.addPreferenceChangeListener(UserPreferences.EDITOR_FONT_PROPERTY,
                (final EditorFont font) -> Platform.runLater(() -> this.editorTabs.setFont(font)));
    }

    private void configureStartView() {
        this.startView = StartView.load();
        this.startView.getViewModel().setExamples(ExampleFiles.find());
        this.startView.setOnNew(() -> {
            handleNew();
            focusEditor();
        });
        this.startView.setOnOpen(() -> {
            handleOpen();
            focusEditor();
        });
        this.startView.setOnOpenFolder(this::handleOpenFolder);
        this.startView.setOnOpenFile(file -> {
            this.editorTabs.open(file);
            focusEditor();
        });

        final var root = this.startView.getRoot();
        root.visibleProperty().bind(this.editorTabs.activeEditorProperty().isNull().and(this.sessionRestored));
        this.editorsPane.getChildren().add(root);
    }

    private void focusEditor() {
        // The editor of a new tab cannot get the focus yet
        Platform.runLater(() -> this.editorTabs.getActiveEditor().ifPresent(EditorView::requestFocus));
    }

    private void updateOpenRecentMenu() {
        final var files = this.userPreferences.getRecentFiles();
        this.startView.getViewModel().setRecentFiles(files);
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
        this.editorTabs.activeEditorProperty().subscribe(_ -> updateMainProgramMenuItem());
        this.editorTabs.mainEditorProperty().subscribe(_ -> updateMainProgramMenuItem());

        // Compile needs open editor
        this.canCompile.bind(this.editorTabs.activeEditorProperty().isNotNull());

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

        // The problems view can be closed
        this.problems.track(this.editorTabs.getSourceOrigins());
        this.problemsButton.textProperty().bind(this.problems.totalProblemsCountProperty()
                .map(count -> Messages.getString("main.problems.pattern").formatted(count)));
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

        // Other programs change files mostly while they are in use, not this window
        this.focusSubscription = this.window.focusedProperty().subscribe(focused -> {
            if (focused.booleanValue()) {
                checkDisk();
            }
        });
        this.diskCheck.play();

        // Open the files of the last session and focus an editor
        Platform.runLater(() -> this.editorSession.restore(this.userPreferences.getSession(), () -> {
            this.sessionRestored.set(true);
            this.editorTabs.getActiveEditor().ifPresent(EditorView::requestFocus);
        }));
    }

    private void checkDisk() {
        this.editorTabs.checkFiles();
        refreshFolder();
    }

    private void themeUpdated(final Theme theme) {
        ThemeManager.applyTheme(this.window.getScene(), theme);
    }

    /// Called for a new theme and, with the automatic theme, for a change of the system.
    private void colorSchemeChanged() {
        ThemeManager.applyStylesheet(this.window.getScene());
        this.editorTabs.getEditors().forEach(EditorView::refreshSyntaxHighlighting);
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
        this.userPreferences.putSession(this.editorSession.getSession());
        this.colorSchemeSubscription.unsubscribe();
        this.focusSubscription.unsubscribe();
        this.diskCheck.stop();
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

        return this.editorTabs.confirmClose();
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

    /// {@return a read-only property indicating whether the active editor has unsaved changes of a file}
    public ReadOnlyBooleanProperty canCompareProperty() {
        return this.canCompare.getReadOnlyProperty();
    }

    /// {@return whether the active editor has unsaved changes of a file}
    public boolean isCanCompare() {
        return this.canCompare.get();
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

    /// {@return a read-only property indicating whether find and replace are available}
    public ReadOnlyBooleanProperty canFindProperty() {
        return this.canFind.getReadOnlyProperty();
    }

    /// {@return whether find and replace are available}
    public boolean isCanFind() {
        return this.canFind.get();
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
        this.editorTabs.openNew();
    }

    @FXML
    private void handleOpen() {
        this.editorTabs.chooseAndOpen();
    }

    @FXML
    private void handleOpenFolder() {
        this.folderChooser.setInitialDirectory(this.userPreferences.getRecentDirectory().toFile());
        Optional.ofNullable(this.folderChooser.showDialog(this.window)).map(File::toPath).ifPresent(this::openFolder);
    }

    @FXML
    private void handleQuickOpen() {
        QuickOpenView.dialog(this.window, this.folder.get(), this.userPreferences.getRecentFiles()).showAndWait()
                .ifPresent(this.editorTabs::open);
    }

    /// Shows a folder in the folder view. The file dialogs start there, too.
    void openFolder(final Path newFolder) {
        this.userPreferences.putFolder(newFolder);
        this.userPreferences.putMostRecentlyUsedDirectory(newFolder);
        this.folder.set(newFolder);
        showView(FolderView.class, this::createFolderView);
        refreshFolder();
    }

    private void refreshFolder() {
        this.primarySideBarTabPane.getTabs().stream().map(Tab::getUserData)
                .forEach(view -> {
                    if (view instanceof final FolderView folderView) {
                        folderView.getViewModel().refresh();
                    }
                });
    }

    private void handleOpenRecent(final ActionEvent event) {
        if (event.getSource() instanceof final MenuItem menuItem && menuItem.getUserData() instanceof final Path file) {
            this.editorTabs.open(file);
        }
    }

    @FXML
    private void handleClearRecent() {
        this.userPreferences.clearRecentFiles();
    }

    @FXML
    private void handleSave() {
        this.editorTabs.getActiveEditor().ifPresent(this.editorTabs::save);
    }

    @FXML
    private void handleSaveAs() {
        this.editorTabs.getActiveEditor().ifPresent(this.editorTabs::saveAs);
    }

    @FXML
    private void handleCompare() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::compareWithFile);
    }

    @FXML
    private void handleClose() {
        this.editorTabs.closeActive();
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
        this.editorTabs.getActiveEditor().ifPresent(EditorView::undo);
    }

    @FXML
    private void handleRedo() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::redo);
    }

    @FXML
    private void handleCut() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::cut);
    }

    @FXML
    private void handleCopy() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::copy);
    }

    @FXML
    private void handlePaste() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::paste);
    }

    @FXML
    private void handleFind() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::find);
    }

    @FXML
    private void handleFindNext() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::findNext);
    }

    @FXML
    private void handleFindPrevious() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::findPrevious);
    }

    @FXML
    private void handleReplace() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::replace);
    }

    @FXML
    private void handleFormat() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::format);
    }

    @FXML
    private void handleGoToLine() {
        this.editorTabs.getActiveEditor().ifPresent(editor -> InputDialogs.ask(this.window,
                Messages.getString("main.goToLine.title"), Messages.getString("main.goToLine.text"),
                Integer.toString(editor.getEditPosition().displayLine()), TextPosition::parse)
                .ifPresent(editor::showEditPosition));
    }

    @FXML
    private void handleNextProblem() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::showNextProblem);
    }

    @FXML
    private void handlePreviousProblem() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::showPreviousProblem);
    }

    @FXML
    private void handleToggleComment() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::toggleComment);
    }

    @FXML
    private void handleDuplicateLines() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::duplicateLines);
    }

    @FXML
    private void handleMoveLinesUp() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::moveLinesUp);
    }

    @FXML
    private void handleMoveLinesDown() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::moveLinesDown);
    }

    @FXML
    private void handleDeleteLines() {
        this.editorTabs.getActiveEditor().ifPresent(EditorView::deleteLines);
    }

    @FXML
    private void handleFindInFiles() {
        final var view = showView(SearchView.class, this::createSearchView);
        // A tab that was just added or selected cannot get the focus yet
        Platform.runLater(view::requestFocus);
    }

    @FXML
    private void handleIncreaseFontSize() {
        changeFontSize(1);
    }

    @FXML
    private void handleDecreaseFontSize() {
        changeFontSize(-1);
    }

    @FXML
    private void handleResetFontSize() {
        this.userPreferences.putEditorFont(
                this.userPreferences.getEditorFont().withSize(EditorFont.DEFAULT.size()));
    }

    @FXML
    private void handleShowFolder() {
        if (this.folder.get() == null) {
            handleOpenFolder();
        } else {
            showView(FolderView.class, this::createFolderView);
        }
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

    private void updateMainProgramMenuItem() {
        this.mainProgramMenuItem.setSelected(isMainProgramActive());
    }

    private boolean isMainProgramActive() {
        final var main = this.editorTabs.getMainEditor();
        return main.isPresent() && main.equals(this.editorTabs.getActiveEditor());
    }

    @FXML
    private void handleMainProgram() {
        this.editorTabs.setMainEditor(isMainProgramActive() ? null : this.editorTabs.getActiveEditor().orElse(null));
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
        if (this.folder.get() != null) {
            showView(FolderView.class, this::createFolderView);
        }
        showView(ReferenceView.class, ReferenceView::load);
        showView(OutlineView.class, this::createOutlineView);
        showView(PipelineView.class, this::createPipelineView);
        showView(RegistersView.class, this::createRegistersView);
        showView(MemoryView.class, this::createMemoryView);
        showView(ProblemsView.class, this::createProblemsView);
        showView(LogView.class, LogView::load);
        showView(ConsoleView.class, ConsoleView::load);
    }

    private FolderView createFolderView() {
        final var view = FolderView.load(this.folder, this.editorTabs);
        view.setOnOpenFile(this.editorTabs::open);
        return view;
    }

    private OutlineView createOutlineView() {
        final var view = OutlineView.load(this.editorTabs.activeEditorProperty());
        view.setOnTextPosition(this.editorTabs::showTextPosition);
        return view;
    }

    private ProblemsView createProblemsView() {
        final var view = ProblemsView.load(this.editorTabs.getSourceOrigins());
        view.setOnTextPosition(this.editorTabs::showTextPosition);
        view.setOnCreateFile(this.editorTabs::createAndOpen);
        return view;
    }

    private SearchView createSearchView() {
        final var view = SearchView.load(this.folder, this.editorTabs::getOpenSources);
        view.setOnOpenMatch(this.editorTabs::showMatch);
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

    private <V extends View<?, ?>> V showView(final Class<V> viewClass, final Supplier<V> viewSupplier) {
        // Try to find the view in any of the view tab panes
        for (final var tabPane : List.of(this.primarySideBarTabPane, this.secondarySideBarTabPane, this.panelTabPane)) {
            for (final var tab : tabPane.getTabs()) {
                final var userData = tab.getUserData();
                if (viewClass.isInstance(userData)) {
                    tabPane.getSelectionModel().select(tab);
                    return viewClass.cast(userData);
                }
            }
        }

        // Create and show the view
        final var view = viewSupplier.get();
        final var tab = ViewTabs.create(view);
        tab.setOnCloseRequest(MainController::viewCloseRequest);
        final var tabPane = switch (view) {
            case FolderView _, OutlineView _, ReferenceView _ -> this.primarySideBarTabPane;
            case RegistersView _, MemoryView _, PipelineView _ -> this.secondarySideBarTabPane;
            case ProblemsView _, LogView _, ConsoleView _, SearchView _ -> this.panelTabPane;
            default -> this.primarySideBarTabPane;
        };
        tabPane.getTabs().add(tab);
        tabPane.getSelectionModel().select(tab);
        return view;
    }

    private static void viewCloseRequest(final Event event) {
        if (event.getSource() instanceof final Tab tab && tab.getUserData() instanceof final View<?, ?> view) {
            view.dispose();
        }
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
        this.canCompare.unbind();
        this.canCompare.set(false);
        if (newEditorView != null) {
            final var editor = newEditorView.getViewModel();
            this.canSave.bind(editor.dirtyProperty());
            this.canCompare.bind(editor.dirtyProperty().and(editor.fileProperty().isNotNull()));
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
        this.canFind.set(newEditorView != null);

        if (newEditorView != null) {
            this.canUndo.bind(newEditorView.undoableProperty());
            this.canRedo.bind(newEditorView.redoableProperty());
            this.canCut.bind(newEditorView.hasSelectionProperty());
            this.canCopy.bind(newEditorView.hasSelectionProperty());
        }
    }

    private void updateEditPositionBinding(final EditorView newEditorView) {
        // Unbind from the old editor
        this.editPositionButton.textProperty().unbind();
        this.editPositionButton.setText("");
        this.problemLabel.textProperty().unbind();
        this.problemLabel.setText("");
        // Bind to new editor
        if (newEditorView != null) {
            this.editPositionButton.textProperty().bind(newEditorView.editPositionProperty()
                    .map(pos -> Messages.getString("main.editPosition.pattern").formatted(
                            Integer.valueOf(pos.displayLine()),
                            Integer.valueOf(pos.displayColumn()))));
            this.problemLabel.textProperty().bind(newEditorView.problemProperty());
        }
    }

    private Optional<CompiledProgram> compile() {
        this.editorTabs.finishProgramChecks();
        return this.editorTabs.getProgramEditor().map(editorView -> {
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
