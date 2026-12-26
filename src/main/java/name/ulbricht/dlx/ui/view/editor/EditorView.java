package name.ulbricht.dlx.ui.view.editor;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.Path;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.Parent;
import javafx.scene.text.Font;
import name.ulbricht.dlx.asm.format.LineEdit;
import name.ulbricht.dlx.asm.linker.BufferProvider;
import name.ulbricht.dlx.ui.view.View;
import name.ulbricht.dlx.ui.view.Views;
import name.ulbricht.dlx.util.TextPosition;

/// View for the editor.
public final class EditorView implements View<Parent, EditorViewModel> {

    /// Loads the editor view from the FXML file with an empty source.
    ///
    /// @param buffers the workspace buffer provider used to resolve `.include`
    ///                directives against open editors
    /// @return The editor view with the loaded content.
    public static EditorView load(final BufferProvider buffers) {
        try {
            return load(null, buffers);
        } catch (final IOException ex) {
            throw new IllegalStateException("Failed to create an editor for an empty source file", ex);
        }
    }

    /// Loads the editor view from the FXML file.
    ///
    /// @param file    the file to load into the editor, or null for an empty editor
    /// @param buffers the workspace buffer provider used to resolve `.include`
    ///                directives against open editors
    /// @return The configured editor view with the loaded content.
    /// @throws IOException if an I/O error occurs while loading the file
    public static EditorView load(final Path file, final BufferProvider buffers) throws IOException {
        requireNonNull(buffers, "buffers must not be null");
        final var controller = Views.<EditorController>loadController(EditorView.class);

        controller.getViewModel().setBufferProvider(buffers);

        if (file != null) {
            controller.getViewModel().loadFile(file);
        } else {
            controller.getViewModel().newFile();
        }

        return new EditorView(controller);
    }

    private final EditorController controller;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper();
    private final ReadOnlyStringWrapper description = new ReadOnlyStringWrapper();

    private EditorView(final EditorController controller) {
        this.controller = requireNonNull(controller);

        final var vm = this.controller.getViewModel();

        // The tab title: name prefixed with a dot when dirty
        this.title.bind(Bindings.createStringBinding(() -> vm.isDirty() ? "● " + vm.getName() : vm.getName(),
                vm.nameProperty(), vm.dirtyProperty()));

        // Use the full file path as the description, or the name for untitled editors
        this.description.bind(vm.fileProperty().map(Path::toString)
                .orElse(vm.getName()));
    }

    /// {@return a read-only property representing the plain name of the editor
    /// (file name or "Untitled"), without any dirty indicator}
    public ReadOnlyStringProperty nameProperty() {
        return this.controller.getViewModel().nameProperty();
    }

    /// {@return the plain name of the editor (file name or "Untitled"), without any
    /// dirty indicator}
    public String getName() {
        return nameProperty().get();
    }

    @Override
    public ReadOnlyStringProperty titleProperty() {
        return this.title.getReadOnlyProperty();
    }

    @Override
    public ReadOnlyStringProperty descriptionProperty() {
        return this.description.getReadOnlyProperty();
    }

    @Override
    public Parent getRoot() {
        return this.controller.getRoot();
    }

    @Override
    public EditorViewModel getViewModel() {
        return this.controller.getViewModel();
    }

    @Override
    public void dispose() {
        this.title.unbind();
        this.description.unbind();
        this.controller.dispose();
    }

    /// Shows how the source differs from the file on the disk. The editor must have a file.
    public void compareWithFile() {
        this.controller.compareWithFile();
    }

    /// {@return the current edit position in the editor}
    public ReadOnlyObjectProperty<TextPosition> editPositionProperty() {
        return this.controller.editPositionProperty();
    }

    /// {@return the current edit position in the editor}
    public TextPosition getEditPosition() {
        return this.controller.getEditPosition();
    }

    /// Changes the font of the source.
    ///
    /// @param font the new font
    public void setFont(final Font font) {
        this.controller.setFont(font);
    }

    /// {@return the messages of the problems at the caret, or an empty text}
    public ReadOnlyStringProperty problemProperty() {
        return this.controller.problemProperty();
    }

    /// Moves the caret to the next problem, after the last one to the first.
    public void showNextProblem() {
        this.controller.showNextProblem();
    }

    /// Moves the caret to the previous problem, before the first one to the last.
    public void showPreviousProblem() {
        this.controller.showPreviousProblem();
    }

    /// {@return a read-only property indicating whether undo is available}
    public ReadOnlyBooleanProperty undoableProperty() {
        return this.controller.undoableProperty();
    }

    /// {@return a read-only property indicating whether redo is available}
    public ReadOnlyBooleanProperty redoableProperty() {
        return this.controller.redoableProperty();
    }

    /// {@return a read-only property indicating whether the editor has a
    /// non-empty selection}
    public ReadOnlyBooleanProperty hasSelectionProperty() {
        return this.controller.hasSelectionProperty();
    }

    /// Undoes the last edit operation.
    public void undo() {
        this.controller.undo();
    }

    /// Redoes the last undone edit operation.
    public void redo() {
        this.controller.redo();
    }

    /// Cuts the current selection to the clipboard.
    public void cut() {
        this.controller.cut();
    }

    /// Copies the current selection to the clipboard.
    public void copy() {
        this.controller.copy();
    }

    /// Pastes the clipboard content at the current caret position.
    public void paste() {
        this.controller.paste();
    }

    /// Arranges the source in columns. A single undo takes this back.
    public void format() {
        this.controller.format();
    }

    /// Turns the selected lines into comments, or back if all of them are comments.
    public void toggleComment() {
        this.controller.editLines(LineEdit::toggleComment);
    }

    /// Duplicates the selected lines and selects the copy.
    public void duplicateLines() {
        this.controller.editLines(LineEdit::duplicate);
    }

    /// Moves the selected lines up by one line.
    public void moveLinesUp() {
        this.controller.editLines(LineEdit::moveUp);
    }

    /// Moves the selected lines down by one line.
    public void moveLinesDown() {
        this.controller.editLines(LineEdit::moveDown);
    }

    /// Deletes the selected lines.
    public void deleteLines() {
        this.controller.editLines(LineEdit::delete);
    }

    /// Shows the bar that finds text. Text selected in a single line becomes the text to find.
    public void find() {
        this.controller.getFindView().show(false);
    }

    /// Shows the bar that finds and replaces text. Text selected in a single line becomes the text to find.
    public void replace() {
        this.controller.getFindView().show(true);
    }

    /// Selects the next match of the text to find, after the last one the first.
    public void findNext() {
        this.controller.getFindView().findNext();
    }

    /// Selects the previous match of the text to find, before the first one the last.
    public void findPrevious() {
        this.controller.getFindView().findPrevious();
    }

    /// Requests keyboard focus for the editor.
    public void requestFocus() {
        this.controller.requestFocus();
    }

    /// Shows the specified edit position in the editor.
    ///
    /// @param position the edit position to show
    public void showEditPosition(final TextPosition position) {
        this.controller.showEditPosition(position);
    }

    /// Selects a match of a search in the editor.
    ///
    /// @param match the position and length of the match
    public void showMatch(final TextPosition match) {
        this.controller.showMatch(match);
    }

    /// Refreshes the syntax highlighting in the editor.
    public void refreshSyntaxHighlighting() {
        this.controller.refreshSyntaxHighlighting();
    }
}
