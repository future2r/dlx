package name.ulbricht.dlx.ui.view.main;

import static java.util.Objects.requireNonNull;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import javafx.stage.FileChooser;
import javafx.stage.Window;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.i18n.Messages;

/// The dialogs for choosing a source file. They start in the folder that was used last.
final class SourceFileDialogs {

    private final FileChooser openFileChooser;
    private final FileChooser saveFileChooser;
    private final UserPreferences userPreferences;
    private final Supplier<Window> window;

    /// Creates the dialogs.
    ///
    /// @param openFileChooser the dialog for opening a file
    /// @param saveFileChooser the dialog for saving a file
    /// @param userPreferences the preferences with the recent folder
    /// @param window          supplies the owner of the dialogs, which exists only after the view is shown
    SourceFileDialogs(final FileChooser openFileChooser, final FileChooser saveFileChooser,
            final UserPreferences userPreferences, final Supplier<Window> window) {
        this.openFileChooser = requireNonNull(openFileChooser);
        this.saveFileChooser = requireNonNull(saveFileChooser);
        this.userPreferences = requireNonNull(userPreferences);
        this.window = requireNonNull(window);

        final var extensionFilters = List.of(
                createExtensionFilter("main.fileChooser.extension.asm", SourceFile.FILE_EXTENSIONS),
                createExtensionFilter("main.fileChooser.extension.all", List.of(".*")));
        this.openFileChooser.getExtensionFilters().addAll(extensionFilters);
        this.saveFileChooser.getExtensionFilters().addAll(extensionFilters);
    }

    private static FileChooser.ExtensionFilter createExtensionFilter(final String key, final List<String> extensions) {
        return new FileChooser.ExtensionFilter(Messages.getString(key),
                extensions.stream().map(extension -> "*" + extension).toList());
    }

    /// {@return the file to open, or empty if the user cancelled}
    Optional<Path> chooseOpenFile() {
        this.openFileChooser.setInitialDirectory(getInitialDirectory());
        return rememberDirectory(this.openFileChooser.showOpenDialog(this.window.get()));
    }

    /// {@return the file to save to, or empty if the user cancelled}
    Optional<Path> chooseSaveFile() {
        this.saveFileChooser.setInitialDirectory(getInitialDirectory());
        return rememberDirectory(this.saveFileChooser.showSaveDialog(this.window.get()));
    }

    private Optional<Path> rememberDirectory(final File selected) {
        final var file = Optional.ofNullable(selected).map(File::toPath);
        file.map(Path::getParent).ifPresent(this.userPreferences::putMostRecentlyUsedDirectory);
        return file;
    }

    /// {@return the folder for the file dialogs}. It is looked up only for a dialog, because a drive
    /// without a connection would delay the start of the application.
    private File getInitialDirectory() {
        return this.userPreferences.getRecentDirectory().toFile();
    }
}
