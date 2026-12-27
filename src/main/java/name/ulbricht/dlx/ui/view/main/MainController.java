package name.ulbricht.dlx.ui.view.main;

import java.io.File;
import java.lang.module.ModuleDescriptor.Version;
import java.nio.file.Path;
import java.util.Optional;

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
import javafx.concurrent.Worker;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyEvent;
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
import name.ulbricht.dlx.ui.view.ViewServices;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.preferences.PreferencesView;
import name.ulbricht.dlx.ui.view.problems.ProblemsViewModel;
import name.ulbricht.dlx.ui.view.quickopen.QuickOpenView;
import name.ulbricht.dlx.ui.view.start.StartView;
import name.ulbricht.dlx.util.TextPosition;

/// Controller for the main application view.
public final class MainController {

    private static final Duration DISK_CHECK_INTERVAL = Duration.seconds(2);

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
    private EditorZoom editorZoom;
    private ToolViews toolViews;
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
        final var fileDialogs = new SourceFileDialogs(this.openFileChooser, this.saveFileChooser,
                this.userPreferences, () -> this.window);
        this.editorTabs = new EditorTabs(this.editorsTabPane, fileDialogs, this.userPreferences, () -> this.window,
                () -> this.toolViews.refreshFolder());
        this.editorSession = new EditorSession(this.editorTabs,
                task -> Thread.ofPlatform().daemon().name("session-reader").start(task), ViewServices.uiExecutor());
        this.folder.set(this.userPreferences.getFolder().orElse(null));
        this.folder.subscribe(this.editorTabs::setBaseFolder);
        this.toolViews = new ToolViews(this.primarySideBarTabPane, this.secondarySideBarTabPane, this.panelTabPane,
                this.folder, this.editorTabs, this.viewModel.processorProperty());

        this.diskCheck.setCycleCount(Animation.INDEFINITE);
        configureStartView();
        observePreferences();
        updateOpenRecentMenu();

        this.editorTabs.activeEditorProperty().subscribe(this::activeEditorChanged);

        configureBuildActions();
        configureProcessorActions();
        configureStatusBar();
        this.runService.setOnFailed(_ -> Alerts.error(this.window, Messages.getString("main.run.error")
                .formatted(this.runService.getException().getMessage())).showAndWait());

        this.toolViews.showDefaults();

        // Elsewhere, such as in the find bar, these keys must not change the source
        this.mainRoot.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (!(event.getTarget() instanceof CodeArea) && this.linesMenu.getItems().stream()
                    .anyMatch(item -> item.getAccelerator().match(event))) {
                event.consume();
            }
        });
        this.editorZoom = new EditorZoom(this.userPreferences);
        this.editorZoom.install(this.mainRoot, this.editorsTabPane);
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
        // Only the items of the files have a path
        this.openRecentMenu.getItems().removeIf(item -> item.getUserData() instanceof Path);
        this.openRecentMenu.getItems().addAll(0, files.stream().map(this::createRecentFileItem).toList());
    }

    private MenuItem createRecentFileItem(final Path file) {
        final var item = new MenuItem(file.toString());
        // An underscore is part of the file name
        item.setMnemonicParsing(false);
        item.setUserData(file);
        item.setOnAction(_ -> this.editorTabs.open(file));
        return item;
    }

    private void configureBuildActions() {
        this.editorTabs.activeEditorProperty().subscribe(_ -> updateMainProgramMenuItem());
        this.editorTabs.mainEditorProperty().subscribe(_ -> updateMainProgramMenuItem());

        this.canCompile.bind(this.editorTabs.activeEditorProperty().isNotNull());
        this.canLoad.bind(this.canCompile.and(this.runService.runningProperty().not()));
    }

    private void configureProcessorActions() {
        final var idle = this.runService.runningProperty().not();
        final var programLoaded = this.viewModel.programIdProperty().isNotNull();
        final var notHalted = this.viewModel.haltedProperty().not();

        this.canRun.bind(programLoaded.and(idle).and(notHalted));
        this.canPause.bind(this.runService.runningProperty());
        this.canStop.bind(this.runService.runningProperty());
        this.canReset.bind(idle);
    }

    private void configureStatusBar() {
        this.runService.stateProperty().subscribe(state -> {
            final var running = state == Worker.State.SCHEDULED || state == Worker.State.RUNNING;
            this.statusLabel.setText(Messages.getString(running ? "main.status.running" : "main.status.idle"));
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

        Platform.runLater(() -> this.editorSession.restore(this.userPreferences.getSession(), () -> {
            this.sessionRestored.set(true);
            this.editorTabs.getActiveEditor().ifPresent(EditorView::requestFocus);
        }));
    }

    private void checkDisk() {
        this.editorTabs.checkFiles();
        this.toolViews.refreshFolder();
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
        this.toolViews.showFolder();
        this.toolViews.refreshFolder();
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
        final var view = this.toolViews.showSearch();
        // A tab that was just added or selected cannot get the focus yet
        Platform.runLater(view::requestFocus);
    }

    @FXML
    private void handleIncreaseFontSize() {
        this.editorZoom.increase();
    }

    @FXML
    private void handleDecreaseFontSize() {
        this.editorZoom.decrease();
    }

    @FXML
    private void handleResetFontSize() {
        this.editorZoom.reset();
    }

    @FXML
    private void handleShowFolder() {
        if (this.folder.get() == null) {
            handleOpenFolder();
        } else {
            this.toolViews.showFolder();
        }
    }

    @FXML
    private void handleShowOutline() {
        this.toolViews.showOutline();
    }

    @FXML
    private void handleShowReference() {
        this.toolViews.showReference();
    }

    @FXML
    private void handleShowRegisters() {
        this.toolViews.showRegisters();
    }

    @FXML
    private void handleShowMemory() {
        this.toolViews.showMemory();
    }

    @FXML
    private void handleShowPipeline() {
        this.toolViews.showPipeline();
    }

    @FXML
    private void handleShowProblems() {
        this.toolViews.showProblems();
    }

    @FXML
    private void handleShowLog() {
        this.toolViews.showLog();
    }

    @FXML
    private void handleShowConsole() {
        this.toolViews.showConsole();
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

    private void activeEditorChanged(final EditorView newEditorView) {
        updateTitleBinding(newEditorView);
        updateCanSaveBinding(newEditorView);
        updateEditBindings(newEditorView);
        updateEditPositionBinding(newEditorView);
    }

    private void updateTitleBinding(final EditorView newEditorView) {
        this.title.unbind();
        this.title.set(Messages.getString("main.title"));
        if (newEditorView != null) {
            this.title.bind(newEditorView.nameProperty()
                    .map(name -> Messages.getString("main.titlePattern").formatted(name)));
        }
    }

    private void updateCanSaveBinding(final EditorView newEditorView) {
        disable(this.canSave);
        this.canSaveAs.set(newEditorView != null);
        disable(this.canCompare);
        if (newEditorView != null) {
            final var editor = newEditorView.getViewModel();
            this.canSave.bind(editor.dirtyProperty());
            this.canCompare.bind(editor.dirtyProperty().and(editor.fileProperty().isNotNull()));
        }
    }

    private void updateEditBindings(final EditorView newEditorView) {
        disable(this.canUndo);
        disable(this.canRedo);
        disable(this.canCut);
        disable(this.canCopy);
        this.canPaste.set(newEditorView != null);
        this.canFind.set(newEditorView != null);

        if (newEditorView != null) {
            this.canUndo.bind(newEditorView.undoableProperty());
            this.canRedo.bind(newEditorView.redoableProperty());
            this.canCut.bind(newEditorView.hasSelectionProperty());
            this.canCopy.bind(newEditorView.hasSelectionProperty());
        }
    }

    private static void disable(final BooleanProperty action) {
        action.unbind();
        action.set(false);
    }

    private void updateEditPositionBinding(final EditorView newEditorView) {
        this.editPositionButton.textProperty().unbind();
        this.editPositionButton.setText("");
        this.problemLabel.textProperty().unbind();
        this.problemLabel.setText("");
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
