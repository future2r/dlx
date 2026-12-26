package name.ulbricht.dlx.ui.view.editor;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.util.List;
import java.util.NavigableSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.util.Subscription;
import jfx.incubator.scene.control.input.KeyBinding;
import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.LineEnding;
import jfx.incubator.scene.control.richtext.TextPos;
import jfx.incubator.scene.control.richtext.model.CodeTextModel;
import jfx.incubator.scene.control.richtext.model.StyledTextModel;
import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.format.LineEdit;
import name.ulbricht.dlx.asm.format.SourceFormatter;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.ui.scene.control.Alerts;
import name.ulbricht.dlx.ui.view.compare.CompareView;
import name.ulbricht.dlx.util.TextPosition;

/// Controller for the editor view.
public final class EditorController {

    /// Creates a change of the selected lines.
    @FunctionalInterface
    interface LineCommand {

        /// {@return the change}
        ///
        /// @param source the lines of the source
        /// @param first  the index of the first selected line
        /// @param last   the index of the last selected line
        LineEdit apply(List<String> source, int first, int last);
    }

    @FXML
    private Parent editorRoot;

    @FXML
    private EditorViewModel viewModel;

    @FXML
    private VBox barsBox;

    @FXML
    private Parent changedBar;

    private FindView findView;

    @FXML
    private CodeArea sourceCodeArea;
    private final CodeTextModel codeModel;
    private final EditorSyntaxDecorator decorator = new EditorSyntaxDecorator();
    private final StyledTextModel.Listener codeModelListener = change -> {
        // Underlining a problem changes only the style
        if (change.isEdit()) {
            editedSourceChanged();
        }
    };

    private boolean updatingFromModel;
    private boolean updatingFromView;

    private final ReadOnlyObjectWrapper<TextPosition> editPosition = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper problem = new ReadOnlyStringWrapper("");
    private ProblemTip problemTip;
    private final ReadOnlyBooleanWrapper hasSelection = new ReadOnlyBooleanWrapper();
    private Subscription sourceSubscription = Subscription.EMPTY;
    private Subscription diagnosticsSubscription = Subscription.EMPTY;
    private boolean diagnosticsChanged;

    /// Creates a new editor controller instance.
    public EditorController() {
        this.codeModel = new CodeTextModel();
        this.codeModel.setDecorator(this.decorator);
        this.codeModel.addListener(this.codeModelListener);
    }

    @FXML
    private void initialize() {
        // Apply the syntax model to the code area
        this.sourceCodeArea.setModel(this.codeModel);

        // The menu uses these keys, with which the code area deletes a line or, on macOS, moves the caret
        final var keys = this.sourceCodeArea.getInputMap();
        keys.disableKeyBinding(KeyBinding.shortcut(KeyCode.D));
        keys.disableKeyBinding(KeyBinding.alt(KeyCode.UP));
        keys.disableKeyBinding(KeyBinding.alt(KeyCode.DOWN));

        // Bind the current text position to the caret position of the code area
        this.editPosition.bind(
                this.sourceCodeArea.caretPositionProperty().map(pos -> new TextPosition(pos.index(), pos.offset()))
                        .orElse(new TextPosition(0, 0)));
        this.editPosition.subscribe(this::updateProblem);
        this.problemTip = new ProblemTip(this.sourceCodeArea,
                (line, column) -> problemMessages(line, column, column + 1, "\n"));

        // Track whether the editor has a non-empty selection
        this.hasSelection.bind(Bindings.createBooleanBinding(
                this.sourceCodeArea::hasNonEmptySelection,
                this.sourceCodeArea.selectionProperty()));

        // The bar asks what to keep after another program changed the file
        this.changedBar.visibleProperty().bind(this.viewModel.changedOnDiskProperty());
        this.changedBar.managedProperty().bind(this.changedBar.visibleProperty());

        this.findView = FindView.load(this.sourceCodeArea, this.viewModel.sourceProperty());
        this.barsBox.getChildren().add(this.findView.getRoot());

        // React on changes of the view model
        this.sourceSubscription = this.viewModel.sourceProperty().subscribe(this::viewModelSourceChanged);
        this.diagnosticsSubscription = this.viewModel.getDiagnostics().subscribe(this::diagnosticsChanged);
    }

    /// Shows how the source differs from the file on the disk.
    @FXML
    void compareWithFile() {
        final var window = this.editorRoot.getScene().getWindow();
        try {
            CompareView.dialog(window, this.viewModel.getName(), SourceFile.read(this.viewModel.getFile()),
                    this.viewModel.getSource()).showAndWait();
        } catch (final IOException ex) {
            Alerts.error(window, Messages.getString("main.open.error").formatted(ex.getMessage())).showAndWait();
        }
    }

    @FXML
    private void handleReload() {
        try {
            this.viewModel.reloadFile();
            this.sourceCodeArea.requestFocus();
        } catch (final IOException ex) {
            Alerts.error(this.editorRoot.getScene().getWindow(),
                    Messages.getString("main.open.error").formatted(ex.getMessage())).showAndWait();
        }
    }

    @FXML
    private void handleKeep() {
        this.viewModel.keepSource();
        this.sourceCodeArea.requestFocus();
    }

    /// {@return the view model of this controller}
    public EditorViewModel getViewModel() {
        return this.viewModel;
    }

    /// {@return the root node of the editor view}
    Parent getRoot() {
        return this.editorRoot;
    }

    void dispose() {
        this.findView.dispose();
        this.sourceSubscription.unsubscribe();
        this.diagnosticsSubscription.unsubscribe();
        this.editPosition.unbind();
        this.hasSelection.unbind();
        this.codeModel.removeListener(this.codeModelListener);
        this.sourceCodeArea.setModel(null);
    }

    void requestFocus() {
        this.sourceCodeArea.requestFocus();
    }

    ReadOnlyObjectProperty<TextPosition> editPositionProperty() {
        return this.editPosition.getReadOnlyProperty();
    }

    TextPosition getEditPosition() {
        return editPositionProperty().get();
    }

    void setFont(final Font font) {
        // The styled parts of the text inherit only a font from CSS
        this.sourceCodeArea.setStyle("-fx-font-family: \"%s\"; -fx-font-size: %dpx;"
                .formatted(font.getFamily(), Integer.valueOf((int) font.getSize())));
    }

    ReadOnlyStringProperty problemProperty() {
        return this.problem.getReadOnlyProperty();
    }

    ReadOnlyBooleanProperty undoableProperty() {
        return this.sourceCodeArea.undoableProperty();
    }

    ReadOnlyBooleanProperty redoableProperty() {
        return this.sourceCodeArea.redoableProperty();
    }

    ReadOnlyBooleanProperty hasSelectionProperty() {
        return this.hasSelection.getReadOnlyProperty();
    }

    void undo() {
        this.sourceCodeArea.undo();
    }

    void redo() {
        this.sourceCodeArea.redo();
    }

    void cut() {
        this.sourceCodeArea.cut();
    }

    void copy() {
        this.sourceCodeArea.copy();
    }

    void paste() {
        this.sourceCodeArea.paste();
    }

    /// Formats the source. This is a single change, so that a single undo takes it back, and the
    /// caret stays at its character.
    void format() {
        final var lines = getLines();
        final var formatted = new SourceFormatter().format(lines);
        final var changed = IntStream.range(0, lines.size())
                .filter(i -> !lines.get(i).equals(formatted.get(i))).summaryStatistics();
        if (changed.getCount() == 0) {
            return;
        }

        final var caret = getEditPosition();
        final var first = changed.getMin();
        final var last = changed.getMax();
        this.sourceCodeArea.replaceText(TextPos.ofLeading(first, 0),
                this.codeModel.getEndOfParagraphTextPos(last),
                String.join("\n", formatted.subList(first, last + 1)));
        moveCaret(new TextPosition(caret.line(),
                moveColumn(lines.get(caret.line()), caret.column(), formatted.get(caret.line()))));
    }

    /// {@return the column in the formatted line in front of the same character, or behind the one
    /// before if there is a space at the column} A column in the indentation becomes its end.
    private static int moveColumn(final String line, final int column, final String formatted) {
        if (line.equals(formatted)) {
            return column;
        }
        final var toNext = line.substring(0, column).isBlank()
                || column < line.length() && !Character.isWhitespace(line.charAt(column));
        var visible = line.substring(0, column).chars().filter(c -> !Character.isWhitespace(c)).count();
        var result = 0;
        while (visible > 0) {
            if (!Character.isWhitespace(formatted.charAt(result))) {
                visible--;
            }
            result++;
        }
        while (toNext && result < formatted.length() && Character.isWhitespace(formatted.charAt(result))) {
            result++;
        }
        return result;
    }

    private List<String> getLines() {
        return IntStream.range(0, this.sourceCodeArea.getParagraphCount())
                .mapToObj(this.sourceCodeArea::getPlainText).toList();
    }

    /// Changes the lines of the selection as a single change. The selection stays at its text.
    ///
    /// @param command creates the change
    void editLines(final LineCommand command) {
        final var selection = this.sourceCodeArea.getSelection();
        if (selection == null) {
            return;
        }
        final var first = selection.getMin().index();
        final var end = selection.getMax();
        // A line without selected characters does not belong to the selection
        final var last = end.index() > first && end.offset() == 0 ? end.index() - 1 : end.index();
        final var lines = getLines();
        final var edit = command.apply(lines, first, last);
        final var replaced = lines.subList(edit.first(), edit.last() + 1);
        if (!replaced.equals(edit.lines())) {
            this.sourceCodeArea.replaceText(TextPos.ofLeading(edit.first(), 0),
                    this.codeModel.getEndOfParagraphTextPos(edit.last()), String.join("\n", edit.lines()));
        }
        if (edit.lines().size() < replaced.size()) {
            moveCaret(new TextPosition(first, selection.getCaret().offset()));
        } else {
            this.sourceCodeArea.select(shift(selection.getAnchor(), lines, edit),
                    shift(selection.getCaret(), lines, edit));
        }
    }

    /// {@return the position of the same character after a change of its line}
    private TextPos shift(final TextPos position, final List<String> lines, final LineEdit edit) {
        final var line = position.index() + edit.shift();
        if (line >= this.sourceCodeArea.getParagraphCount()) {
            // The selection ended at the start of the line that is above the moved ones now
            return this.sourceCodeArea.getDocumentEnd();
        }
        final var changed = edit.shift() == 0 && line <= edit.last();
        return limit(line, changed ? shiftColumn(lines.get(line), position.offset(),
                edit.lines().get(line - edit.first())) : position.offset());
    }

    /// {@return the column after a text was inserted into the line or removed from it}
    private static int shiftColumn(final String line, final int column, final String changed) {
        var start = 0;
        while (start < Math.min(line.length(), changed.length()) && line.charAt(start) == changed.charAt(start)) {
            start++;
        }
        return column <= start ? column : Math.max(start, column + changed.length() - line.length());
    }

    FindView getFindView() {
        return this.findView;
    }

    void showEditPosition(final TextPosition position) {
        requireNonNull(position);

        this.sourceCodeArea.requestFocus();
        moveCaret(position);
    }

    /// Moves the caret to the next problem, after the last one to the first.
    void showNextProblem() {
        final var positions = problemPositions();
        final var next = positions.higher(getEditPosition());
        if (!positions.isEmpty()) {
            showEditPosition(next == null ? positions.first() : next);
        }
    }

    /// Moves the caret to the previous problem, before the first one to the last.
    void showPreviousProblem() {
        final var positions = problemPositions();
        final var previous = positions.lower(getEditPosition());
        if (!positions.isEmpty()) {
            showEditPosition(previous == null ? positions.last() : previous);
        }
    }

    private NavigableSet<TextPosition> problemPositions() {
        return this.decorator.problemPositions(this.sourceCodeArea.getParagraphCount(),
                this.sourceCodeArea::getPlainText);
    }

    /// Shows the message of the problem at the caret, also directly behind it.
    private void updateProblem() {
        final var position = getEditPosition();
        this.problem.set(problemMessages(position.line(), position.column() - 1, position.column() + 1, "; "));
    }

    private String problemMessages(final int line, final int start, final int end, final String separator) {
        return line >= this.sourceCodeArea.getParagraphCount() ? ""
                : this.decorator.problems(line, this.sourceCodeArea.getPlainText(line), start, end).stream()
                        .map(Diagnostic::message).distinct().collect(Collectors.joining(separator));
    }

    void showMatch(final TextPosition match) {
        requireNonNull(match);

        this.sourceCodeArea.requestFocus();
        this.sourceCodeArea.select(limit(match.line(), match.column()),
                limit(match.line(), match.column() + match.length()));
    }

    private void moveCaret(final TextPosition position) {
        this.sourceCodeArea.select(limit(position.line(), position.column()));
    }

    /// The text may have been changed since the position was determined.
    private TextPos limit(final int line, final int column) {
        final var existingLine = Math.min(line, this.sourceCodeArea.getParagraphCount() - 1);
        return TextPos.ofLeading(existingLine,
                Math.min(column, this.sourceCodeArea.getPlainText(existingLine).length()));
    }

    /// Updates the view model when the user edits the source code.
    private void editedSourceChanged() {
        if (!this.updatingFromModel) {
            this.updatingFromView = true;
            try {
                final var source = this.sourceCodeArea.getText();
                this.viewModel.setSource(source);
                this.viewModel.updateDirty();
            } finally {
                this.updatingFromView = false;
            }
        }
    }

    /// Updates the code area when the view model's source code changes. The new
    /// text is not part of the undo history, its line separator is kept when the text is edited, and
    /// the caret stays in its line.
    private void viewModelSourceChanged() {
        if (!this.updatingFromView) {
            this.updatingFromModel = true;
            try {
                final var source = this.viewModel.getSource();
                final var position = getEditPosition();
                this.codeModel.setUndoRedoEnabled(false);
                this.sourceCodeArea.setText(source);
                this.sourceCodeArea.setLineEnding(lineEndingOf(source));
                moveCaret(position);
            } finally {
                this.codeModel.setUndoRedoEnabled(true);
                this.updatingFromModel = false;
            }
        }
    }

    /// Underlines the problems later: they change several times for every edit, and while the code
    /// area does not know the new text yet.
    private void diagnosticsChanged() {
        if (!this.diagnosticsChanged) {
            this.diagnosticsChanged = true;
            Platform.runLater(this::underlineProblems);
        }
    }

    private void underlineProblems() {
        this.diagnosticsChanged = false;
        this.decorator.setDiagnostics(this.viewModel.getDiagnostics()).ifPresent(lines -> {
            // The old problems can be behind the end of the new text
            final var last = this.codeModel.size() - 1;
            this.codeModel.fireStyleChangeEvent(TextPos.ofLeading(Math.min(lines.getMin(), last), 0),
                    this.codeModel.getEndOfParagraphTextPos(Math.min(lines.getMax(), last)));
        });
        this.problemTip.hide();
        updateProblem();
    }

    private static LineEnding lineEndingOf(final String source) {
        if (source.contains("\r\n")) {
            return LineEnding.CRLF;
        }
        if (source.contains("\n")) {
            return LineEnding.LF;
        }
        return source.contains("\r") ? LineEnding.CR : LineEnding.system();
    }

    void refreshSyntaxHighlighting() {
        this.sourceCodeArea.applyCss();
        this.sourceCodeArea.layout();
    }
}
