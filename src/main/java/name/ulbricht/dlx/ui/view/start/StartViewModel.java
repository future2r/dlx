package name.ulbricht.dlx.ui.view.start;

import java.nio.file.Path;
import java.util.List;

import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/// View model for the start page.
public final class StartViewModel {

    private final ReadOnlyListWrapper<Path> recentFiles = new ReadOnlyListWrapper<>(
            FXCollections.observableArrayList());
    private final ReadOnlyListWrapper<Path> examples = new ReadOnlyListWrapper<>(FXCollections.observableArrayList());

    /// Creates a new start view model instance.
    public StartViewModel() {
    }

    /// {@return a read-only property for the recently opened files}
    public ReadOnlyListProperty<Path> recentFilesProperty() {
        return this.recentFiles.getReadOnlyProperty();
    }

    /// {@return the recently opened files}
    public ObservableList<Path> getRecentFiles() {
        return FXCollections.unmodifiableObservableList(this.recentFiles.get());
    }

    /// Changes the recently opened files.
    ///
    /// @param files the files, the most recent one first
    public void setRecentFiles(final List<Path> files) {
        this.recentFiles.setAll(files);
    }

    /// {@return a read-only property for the example programs}
    public ReadOnlyListProperty<Path> examplesProperty() {
        return this.examples.getReadOnlyProperty();
    }

    /// {@return the example programs}
    public ObservableList<Path> getExamples() {
        return FXCollections.unmodifiableObservableList(this.examples.get());
    }

    /// Changes the example programs.
    ///
    /// @param files the files of the programs
    public void setExamples(final List<Path> files) {
        this.examples.setAll(files);
    }
}
