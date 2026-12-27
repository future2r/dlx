package name.ulbricht.dlx.ui.view.main;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.util.Duration;
import javafx.util.Subscription;
import name.ulbricht.dlx.ui.view.editor.EditorViewModel;
import name.ulbricht.dlx.ui.view.problems.SourceOrigin;
import name.ulbricht.dlx.ui.workspace.OpenBuffers;

/// The programs of the open editors: collects the sources that can have problems and checks the
/// programs when the user stops typing.
final class OpenPrograms {

    /// How long the user has to stop typing until the programs are checked.
    private static final Duration TYPING_PAUSE = Duration.millis(500);

    private final ObservableList<SourceOrigin> sourceOrigins = FXCollections.observableArrayList();
    private final ObservableList<SourceOrigin> unmodifiableSourceOrigins = FXCollections
            .unmodifiableObservableList(this.sourceOrigins);
    private final OpenBuffers openBuffers = new OpenBuffers();
    // The editors in the order they were added, which keeps the order of the groups in the problems view
    private final Map<EditorViewModel, Subscription> subscriptions = new LinkedHashMap<>();
    private final PauseTransition typingPause = new PauseTransition(TYPING_PAUSE);

    OpenPrograms() {
        this.typingPause.setOnFinished(_ -> checkPrograms());
    }

    /// {@return the open editors and the files they include, which can all have problems}
    ObservableList<SourceOrigin> getSourceOrigins() {
        return this.unmodifiableSourceOrigins;
    }

    /// {@return the texts of the open editors, which take the place of their files in includes}
    OpenBuffers getOpenBuffers() {
        return this.openBuffers;
    }

    /// Sets the folder in which programs that have never been saved look for the files they include.
    ///
    /// @param folder the folder, or `null` for none
    void setBaseFolder(final Path folder) {
        this.openBuffers.setBaseFolder(folder);
    }

    /// Adds the program of an editor and follows its changes.
    ///
    /// @param editor the editor
    void add(final EditorViewModel editor) {
        if (this.subscriptions.containsKey(editor)) {
            return;
        }
        this.openBuffers.add(editor);
        final var includedSubscription = editor.includedOriginsProperty().subscribe(this::rebuildSourceOrigins);
        // The problems are grouped by file
        final var fileSubscription = editor.fileProperty().subscribe(this::rebuildSourceOrigins);
        // Every edit links the program again. Reading the value is necessary to be notified again.
        final var programSubscription = editor.parsedProgramProperty().subscribe(() -> {
            editor.getParsedProgram();
            this.typingPause.playFromStart();
        });
        this.subscriptions.put(editor, includedSubscription.and(fileSubscription).and(programSubscription));
        rebuildSourceOrigins();
        this.typingPause.playFromStart();
    }

    /// Removes the program of an editor.
    ///
    /// @param editor the editor
    void remove(final EditorViewModel editor) {
        final var subscription = this.subscriptions.remove(editor);
        if (subscription != null) {
            subscription.unsubscribe();
        }
        this.openBuffers.remove(editor);
        rebuildSourceOrigins();
        this.typingPause.playFromStart();
    }

    /// Looks for the problems that only the compiler finds. A file that another open program includes
    /// is checked as a part of that program, because it can use labels from there.
    private void checkPrograms() {
        final var editors = List.copyOf(this.subscriptions.keySet());
        for (final var editor : editors) {
            if (editors.stream().anyMatch(other -> other != editor && other.includes(editor::hasFile))) {
                editor.discardCheck();
            } else {
                editor.checkProgram();
            }
        }
    }

    /// First the editors, then the files they include. The problems view combines the origins of the
    /// same file.
    private void rebuildSourceOrigins() {
        final var editors = this.subscriptions.keySet();
        final var origins = new ArrayList<SourceOrigin>(editors);
        editors.forEach(editor -> origins.addAll(editor.includedOriginsProperty().get()));
        this.sourceOrigins.setAll(origins);
    }
}
