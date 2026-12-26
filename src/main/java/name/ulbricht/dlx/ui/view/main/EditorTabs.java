package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.io.File;
import java.io.IOException;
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
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Subscription;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.event.TextPositionEvent;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.control.Alerts;
import name.ulbricht.dlx.ui.view.editor.EditorView;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;
import name.ulbricht.dlx.ui.view.problems.SourceOrigin;
import name.ulbricht.dlx.ui.workspace.OpenBuffers;

/// The tabs with the source editors of the main view: opens, finds, saves and closes them and
/// collects the sources that can have problems.
final class EditorTabs {

    private final TabPane tabPane;
    private final FileChooser openFileChooser;
    private final FileChooser saveFileChooser;
    private final UserPreferences userPreferences;
    private final Supplier<Window> window;

    private final ReadOnlyObjectWrapper<EditorView> activeEditor = new ReadOnlyObjectWrapper<>();
    private final ObservableList<SourceOrigin> sourceOrigins = FXCollections.observableArrayList();
    private final ObservableList<SourceOrigin> unmodifiableSourceOrigins = FXCollections
            .unmodifiableObservableList(this.sourceOrigins);
    private final OpenBuffers openBuffers = new OpenBuffers();
    // LinkedHashMap so rebuildSourceOrigins iterates editors in attach order;
    // this keeps the Problems-view group order stable across rebuilds.
    private final Map<EditorViewModel, Subscription> includedOriginsSubscriptions = new LinkedHashMap<>();

    /// Creates the management of the editor tabs.
    ///
    /// @param tabPane         the empty tab pane for the editors
    /// @param openFileChooser the dialog for opening a file
    /// @param saveFileChooser the dialog for saving a file
    /// @param userPreferences the preferences with the recent files and folder
    /// @param window          supplies the owner of the dialogs, which exists only after the view is shown
    EditorTabs(final TabPane tabPane, final FileChooser openFileChooser, final FileChooser saveFileChooser,
            final UserPreferences userPreferences, final Supplier<Window> window) {
        this.tabPane = requireNonNull(tabPane);
        this.openFileChooser = requireNonNull(openFileChooser);
        this.saveFileChooser = requireNonNull(saveFileChooser);
        this.userPreferences = requireNonNull(userPreferences);
        this.window = requireNonNull(window);

        configureFileChoosers();

        this.activeEditor.bind(this.tabPane.getSelectionModel().selectedItemProperty()
                .map(tab -> getEditor(tab).orElse(null)));
        this.tabPane.getTabs().addListener((ListChangeListener<Tab>) this::tabsChanged);
    }

    private void configureFileChoosers() {
        // Set initial directory from preference
        updateFileChooserDirectories();
        this.userPreferences.addPreferenceChangeListener(UserPreferences.RECENT_DIRECTORY_PROPERTY,
                _ -> Platform.runLater(this::updateFileChooserDirectories));

        // Set the extension filters for the file choosers
        final var extensionFilters = List.of(
                createExtensionFilter("main.fileChooser.extension.asm", SourceFile.FILE_EXTENSIONS),
                createExtensionFilter("main.fileChooser.extension.all", List.of(".*")));
        this.openFileChooser.getExtensionFilters().addAll(extensionFilters);
        this.saveFileChooser.getExtensionFilters().addAll(extensionFilters);
    }

    /// {@return a read-only property with the editor of the selected tab, or `null` without a tab}
    ReadOnlyObjectProperty<EditorView> activeEditorProperty() {
        return this.activeEditor.getReadOnlyProperty();
    }

    /// {@return the editor of the selected tab}
    Optional<EditorView> getActiveEditor() {
        return Optional.ofNullable(this.activeEditor.get());
    }

    /// {@return the editors of all tabs}
    List<EditorView> getEditors() {
        return this.tabPane.getTabs().stream()
                .map(EditorTabs::getEditor)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .toList();
    }

    /// {@return the open editors and the files they include, which can all have problems}
    ObservableList<SourceOrigin> getSourceOrigins() {
        return this.unmodifiableSourceOrigins;
    }

    /// Looks whether other programs changed the files of the open editors.
    void checkFiles() {
        getEditors().forEach(editorView -> editorView.getViewModel().checkFile());
    }

    /// Asks for every modified editor whether to save it.
    ///
    /// @return `true` if all changes were saved or discarded, `false` if the user cancelled
    boolean confirmClose() {
        return getEditors().stream().allMatch(this::confirmSaveIfDirty);
    }

    /// Opens a tab with a new program.
    void openNew() {
        add(EditorView.load(this.openBuffers));
    }

    /// Asks for a file and opens it.
    void chooseAndOpen() {
        chooseOpenFile().ifPresent(this::open);
    }

    /// Opens a file. If it is already open, its tab is selected.
    ///
    /// @param file the file to open
    void open(final Path file) {
        findTab(file).ifPresentOrElse(tab -> {
            this.tabPane.getSelectionModel().select(tab);
            this.userPreferences.addRecentFile(file);
        }, () -> {
            try {
                add(EditorView.load(file, this.openBuffers));
                this.userPreferences.addRecentFile(file);
            } catch (final IOException ex) {
                if (Files.notExists(file)) {
                    this.userPreferences.removeRecentFile(file);
                }
                Alerts.error(this.window.get(), Messages.getString("main.open.error").formatted(ex.getMessage()))
                        .showAndWait();
            }
        });
    }

    private Optional<Tab> findTab(final Path file) {
        final var canonical = SourceFile.canonicalPath(file);
        return this.tabPane.getTabs().stream()
                .filter(tab -> getEditor(tab)
                        .flatMap(view -> view.getViewModel().path())
                        .map(SourceFile::canonicalPath)
                        .filter(canonical::equals)
                        .isPresent())
                .findFirst();
    }

    private void add(final EditorView editorView) {
        final var tab = ViewTabs.create(editorView);

        tab.setOnCloseRequest(event -> {
            if (!confirmSaveIfDirty(editorView)) {
                event.consume();
            }
        });
        tab.setOnClosed(_ -> editorView.dispose());

        this.tabPane.getTabs().add(tab);
        this.tabPane.getSelectionModel().select(tab);
    }

    private static Optional<EditorView> getEditor(final Tab tab) {
        if (tab != null && tab.getUserData() instanceof final EditorView editorView) {
            return Optional.of(editorView);
        }
        return Optional.empty();
    }

    /// Shows the position of an event in the editor of its source, which is opened if necessary.
    ///
    /// @param event the event with the source and the position
    void showTextPosition(final TextPositionEvent event) {
        final var sourceId = event.getSourceId();
        final var existingTab = findTab(sourceId);
        if (existingTab.isPresent()) {
            this.tabPane.getSelectionModel().select(existingTab.get());
            getEditor(existingTab.get()).ifPresent(
                    editorView -> editorView.showEditPosition(event.getTextPosition()));
            return;
        }

        // No open tab carries this sourceId directly. If it corresponds to a
        // virtual origin (a file included from a master), open or focus that
        // file's tab and navigate to the same position.
        findVirtualOriginPath(sourceId).ifPresent(path -> {
            open(path);
            findTab(path).flatMap(EditorTabs::getEditor).ifPresent(
                    editorView -> editorView.showEditPosition(event.getTextPosition()));
        });
    }

    private Optional<Path> findVirtualOriginPath(final UUID sourceId) {
        return this.sourceOrigins.stream()
                .filter(origin -> sourceId.equals(origin.id()))
                .findFirst()
                .flatMap(SourceOrigin::path);
    }

    private Optional<Tab> findTab(final UUID sourceId) {
        return this.tabPane.getTabs().stream()
                .filter(tab -> getEditor(tab)
                        .map(view -> Boolean.valueOf(sourceId.equals(view.getViewModel().id())))
                        .orElse(Boolean.FALSE).booleanValue())
                .findFirst();
    }

    private void tabsChanged(final ListChangeListener.Change<? extends Tab> change) {
        while (change.next()) {
            if (change.wasRemoved()) {
                for (final var tab : change.getRemoved()) {
                    getEditor(tab).ifPresent(view -> detachEditor(view.getViewModel()));
                }
            }
            if (change.wasAdded()) {
                for (final var tab : change.getAddedSubList()) {
                    getEditor(tab).ifPresent(view -> attachEditor(view.getViewModel()));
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

        final var result = Alerts.confirmation(this.window.get(), message).showAndWait().orElse(ButtonType.CANCEL);
        if (result == ButtonType.CANCEL) {
            return false;
        }
        if (result == ButtonType.NO) {
            return true;
        }
        return save(editor);
    }

    /// Saves the editor. If the editor has no file yet, prompts for a file name.
    ///
    /// @return `true` if the file was saved, `false` if the user cancelled or an
    ///         error occurred
    boolean save(final EditorView editor) {
        final var file = editor.getViewModel().getFile();
        if (file == null) {
            return saveAs(editor);
        }
        return saveToFile(editor, file);
    }

    /// Prompts for a file name and saves the editor.
    ///
    /// @return `true` if the file was saved, `false` if the user cancelled or an
    ///         error occurred
    boolean saveAs(final EditorView editor) {
        return chooseSaveFile().map(file -> Boolean.valueOf(saveAs(editor, file))).orElse(Boolean.FALSE)
                .booleanValue();
    }

    /// Saves the editor to the given file unless another editor has this file open:
    /// saving that editor later would overwrite the file with its older text.
    ///
    /// @return `true` if the file was saved
    boolean saveAs(final EditorView editor, final Path file) {
        if (findTab(file).flatMap(EditorTabs::getEditor).filter(other -> other != editor).isPresent()) {
            Alerts.error(this.window.get(), Messages.getString("main.save.alreadyOpen").formatted(file)).showAndWait();
            return false;
        }
        if (!saveToFile(editor, file)) {
            return false;
        }
        this.userPreferences.addRecentFile(file);
        return true;
    }

    private boolean saveToFile(final EditorView editor, final Path file) {
        final var editorViewModel = editor.getViewModel();
        if (editorViewModel.overwritesForeignChanges(file) && !confirmSave("main.save.changedOnDisk", editor)
                || editorViewModel.unifiesLineEnds(file) && !confirmSave("main.save.mixedLineEnds", editor)) {
            return false;
        }
        try {
            editorViewModel.saveFile(file);
            return true;
        } catch (final IOException ex) {
            Alerts.error(this.window.get(), Messages.getString("main.save.error").formatted(ex.getMessage()))
                    .showAndWait();
            return false;
        }
    }

    /// Asks whether to save an editor although something in its file gets lost.
    private boolean confirmSave(final String key, final EditorView editor) {
        final var message = Messages.getString(key).formatted(editor.getName());
        return Alerts.warning(this.window.get(), message, Messages.getString("main.save.anyway")).showAndWait()
                .filter(button -> button.getButtonData() == ButtonData.OK_DONE).isPresent();
    }

    private Optional<Path> chooseOpenFile() {
        final var selectedFile = Optional.ofNullable(this.openFileChooser.showOpenDialog(this.window.get()))
                .map(File::toPath);

        selectedFile.ifPresent(file -> this.userPreferences.putMostRecentlyUsedDirectory(file.getParent()));

        return selectedFile;
    }

    private Optional<Path> chooseSaveFile() {
        final var selectedFile = Optional.ofNullable(this.saveFileChooser.showSaveDialog(this.window.get()))
                .map(File::toPath);

        selectedFile.ifPresent(file -> this.userPreferences.putMostRecentlyUsedDirectory(file.getParent()));

        return selectedFile;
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
}
