package name.ulbricht.dlx.ui.view.editor;

import java.util.Optional;

import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.util.Subscription;
import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.util.TextPosition;

/// Controller for the bar that finds and replaces text in an editor.
public final class FindController {

    // Text fields and the code area delete a character with these keys before the menu gets them
    private static final KeyCombination REPLACE_KEYS = new KeyCodeCombination(KeyCode.H,
            KeyCombination.SHORTCUT_DOWN);

    @FXML
    private Parent findRoot;

    @FXML
    private TextField queryField;

    @FXML
    private ToggleButton matchCaseToggleButton;

    @FXML
    private ToggleButton wholeWordToggleButton;

    @FXML
    private Button previousButton;

    @FXML
    private Button nextButton;

    @FXML
    private Label statusLabel;

    @FXML
    private Parent replaceRow;

    @FXML
    private TextField replacementField;

    @FXML
    private Button replaceButton;

    @FXML
    private Button replaceAllButton;

    private final FindViewModel viewModel = new FindViewModel();
    private CodeArea codeArea;
    private Subscription selectionSubscription = Subscription.EMPTY;

    /// Creates a new find controller instance.
    public FindController() {
    }

    @FXML
    private void initialize() {
        this.findRoot.managedProperty().bind(this.findRoot.visibleProperty());
        this.replaceRow.managedProperty().bind(this.replaceRow.visibleProperty());

        this.viewModel.queryProperty().bind(this.queryField.textProperty());
        this.viewModel.replacementProperty().bind(this.replacementField.textProperty());
        this.viewModel.matchCaseProperty().bind(this.matchCaseToggleButton.selectedProperty());
        this.viewModel.wholeWordProperty().bind(this.wholeWordToggleButton.selectedProperty());

        final var noMatches = this.viewModel.matchesProperty().map(matches -> Boolean.valueOf(matches.isEmpty()));
        this.previousButton.disableProperty().bind(noMatches);
        this.nextButton.disableProperty().bind(noMatches);
        this.replaceButton.disableProperty().bind(noMatches);
        this.replaceAllButton.disableProperty().bind(noMatches);

        this.findRoot.addEventFilter(KeyEvent.KEY_PRESSED, this::keyPressed);
    }

    /// Connects the bar with the editor it belongs to.
    void connect(final CodeArea area, final ObservableValue<String> source) {
        this.codeArea = area;
        area.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (REPLACE_KEYS.match(event)) {
                show(true);
                event.consume();
            }
        });
        this.viewModel.sourceProperty().bind(source);
        this.viewModel.matchesProperty().subscribe(this::updateStatus);
        // Another text without a match does not change the matches
        this.viewModel.queryProperty().subscribe(this::updateStatus);
        this.selectionSubscription = area.selectionProperty().subscribe(this::updateStatus);

        // Typing shows the first match from the selection on
        this.viewModel.queryProperty().subscribe(this::showFirstMatch);
        this.viewModel.matchCaseProperty().subscribe(this::showFirstMatch);
        this.viewModel.wholeWordProperty().subscribe(this::showFirstMatch);
    }

    Parent getRoot() {
        return this.findRoot;
    }

    void dispose() {
        this.selectionSubscription.unsubscribe();
        this.viewModel.sourceProperty().unbind();
    }

    void show(final boolean replace) {
        this.findRoot.setVisible(true);
        this.replaceRow.setVisible(replace);

        final var selection = this.codeArea.getSelection();
        if (selection != null && !selection.isCollapsed()
                && selection.getMin().index() == selection.getMax().index()) {
            final var text = this.codeArea.getPlainText(selection.getMin().index())
                    .substring(selection.getMin().offset(), selection.getMax().offset());
            // A text field removes tabs, and the rest would not be found
            if (text.indexOf('\t') < 0) {
                this.queryField.setText(text);
            }
        }
        focusQuery();
    }

    private void focusQuery() {
        this.queryField.requestFocus();
        this.queryField.selectAll();
    }

    void findNext() {
        if (prepareSearch()) {
            select(this.viewModel.next(selectionEnd()));
        }
    }

    void findPrevious() {
        if (prepareSearch()) {
            select(this.viewModel.previous(selectionStart()));
        }
    }

    /// {@return whether there is a match} Otherwise the bar is shown, which tells the reason.
    private boolean prepareSearch() {
        if (this.queryField.getText().isEmpty()) {
            show(this.replaceRow.isVisible());
        } else if (this.viewModel.getMatches().isEmpty()) {
            this.findRoot.setVisible(true);
            focusQuery();
        }
        return !this.viewModel.getMatches().isEmpty();
    }

    @FXML
    private void handleNext() {
        findNext();
    }

    @FXML
    private void handlePrevious() {
        findPrevious();
    }

    @FXML
    private void handleReplace() {
        // Never replace a match that the user has not seen
        selectedMatch().ifPresent(match -> {
            this.codeArea.replaceText(startOf(match), endOf(match), this.replacementField.getText());
            this.codeArea.select(TextPos.ofLeading(match.line(),
                    match.column() + this.replacementField.getText().length()));
        });
        select(this.viewModel.next(selectionEnd()));
    }

    @FXML
    private void handleReplaceAll() {
        final var matches = this.viewModel.getMatches();
        if (!matches.isEmpty()) {
            // A single change, so that a single undo takes it back
            final var start = startOf(matches.getFirst());
            this.codeArea.replaceText(start, endOf(matches.getLast()), this.viewModel.replaceMatches());
            this.codeArea.select(start);
            this.statusLabel.setText(Messages.getString("find.replaced.text").formatted(matches.size()));
        }
    }

    @FXML
    private void handleClose() {
        this.findRoot.setVisible(false);
        this.codeArea.requestFocus();
    }

    private void keyPressed(final KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE) {
            handleClose();
            event.consume();
        } else if (event.getCode() == KeyCode.ENTER && event.isShiftDown()
                && event.getTarget() == this.queryField) {
            findPrevious();
            event.consume();
        } else if (REPLACE_KEYS.match(event)) {
            this.replaceRow.setVisible(true);
            this.replacementField.requestFocus();
            event.consume();
        }
    }

    private void showFirstMatch() {
        if (!this.viewModel.getMatches().isEmpty()) {
            select(this.viewModel.next(selectionStart()));
        }
    }

    private void select(final Optional<TextPosition> match) {
        match.ifPresent(m -> this.codeArea.select(startOf(m), endOf(m)));
    }

    private Optional<TextPosition> selectedMatch() {
        final var start = selectionStart();
        final var end = selectionEnd();
        return this.viewModel.getMatches().stream()
                .filter(match -> match.line() == start.line() && match.column() == start.column()
                        && match.line() == end.line() && match.column() + match.length() == end.column())
                .findFirst();
    }

    private TextPosition selectionStart() {
        final var selection = this.codeArea.getSelection();
        return selection == null ? new TextPosition(0, 0) : positionOf(selection.getMin());
    }

    private TextPosition selectionEnd() {
        final var selection = this.codeArea.getSelection();
        return selection == null ? new TextPosition(0, 0) : positionOf(selection.getMax());
    }

    private static TextPosition positionOf(final TextPos position) {
        return new TextPosition(position.index(), position.offset());
    }

    private static TextPos startOf(final TextPosition match) {
        return TextPos.ofLeading(match.line(), match.column());
    }

    private static TextPos endOf(final TextPosition match) {
        return TextPos.ofLeading(match.line(), match.column() + match.length());
    }

    private void updateStatus() {
        final var matches = this.viewModel.getMatches();
        final String status;
        if (this.queryField.getText().isEmpty()) {
            status = "";
        } else if (matches.isEmpty()) {
            status = Messages.getString("find.none.text");
        } else {
            status = selectedMatch()
                    .map(match -> Messages.getString("find.position.text")
                            .formatted(matches.indexOf(match) + 1, matches.size()))
                    .orElseGet(() -> Messages.getString("find.count.text").formatted(matches.size()));
        }
        this.statusLabel.setText(status);
    }
}
