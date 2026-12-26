package name.ulbricht.dlx.ui.view.start;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.function.Consumer;

import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import name.ulbricht.dlx.ui.stage.AppIcons;

/// Controller for the start page.
public final class StartController {

    private static final Integer ICON_SIZE = Integer.valueOf(64);

    @FXML
    private Parent startRoot;

    @FXML
    private StartViewModel viewModel;

    @FXML
    private ImageView iconView;

    @FXML
    private Node recentFilesPane;
    @FXML
    private Pane recentFilesBox;

    @FXML
    private Node examplesPane;
    @FXML
    private Pane examplesBox;

    private Runnable onNew = () -> { };
    private Runnable onOpen = () -> { };
    private Runnable onOpenFolder = () -> { };
    private Consumer<Path> onOpenFile = _ -> { };

    /// Creates a new start controller instance.
    public StartController() {
    }

    @FXML
    private void initialize() {
        this.iconView.setImage(AppIcons.images().get(AppIcons.SIZES.indexOf(ICON_SIZE)));
        showFiles(this.viewModel.recentFilesProperty(), this.recentFilesPane, this.recentFilesBox);
        showFiles(this.viewModel.examplesProperty(), this.examplesPane, this.examplesBox);
    }

    private void showFiles(final ObservableList<Path> files, final Node pane, final Pane box) {
        files.subscribe(() -> updateLinks(files, pane, box));
        updateLinks(files, pane, box);
    }

    private void updateLinks(final ObservableList<Path> files, final Node pane, final Pane box) {
        pane.setVisible(!files.isEmpty());
        pane.setManaged(!files.isEmpty());
        box.getChildren().setAll(files.stream().map(this::createLink).toList());
    }

    private Hyperlink createLink(final Path file) {
        final var link = new Hyperlink(file.getFileName().toString());
        // An underscore is part of the file name
        link.setMnemonicParsing(false);
        link.setTooltip(new Tooltip(file.toString()));
        link.setOnAction(_ -> this.onOpenFile.accept(file));
        return link;
    }

    /// {@return the root node of the start page}
    Parent getRoot() {
        return this.startRoot;
    }

    StartViewModel getViewModel() {
        return this.viewModel;
    }

    void setOnNew(final Runnable handler) {
        this.onNew = requireNonNull(handler);
    }

    void setOnOpen(final Runnable handler) {
        this.onOpen = requireNonNull(handler);
    }

    void setOnOpenFolder(final Runnable handler) {
        this.onOpenFolder = requireNonNull(handler);
    }

    void setOnOpenFile(final Consumer<Path> handler) {
        this.onOpenFile = requireNonNull(handler);
    }

    @FXML
    private void handleNew() {
        this.onNew.run();
    }

    @FXML
    private void handleOpen() {
        this.onOpen.run();
    }

    @FXML
    private void handleOpenFolder() {
        this.onOpenFolder.run();
    }
}
