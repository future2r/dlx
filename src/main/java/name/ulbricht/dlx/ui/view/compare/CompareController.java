package name.ulbricht.dlx.ui.view.compare;

import static java.util.Objects.requireNonNull;

import java.util.Map;
import java.util.function.Function;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import name.ulbricht.dlx.util.TextComparison.Kind;
import name.ulbricht.dlx.util.TextComparison.Line;
import name.ulbricht.dlx.util.TextComparison.Row;

/// Controller for the compare dialog.
public final class CompareController {

    private static final Map<Kind, PseudoClass> PSEUDO_CLASSES = Map.of(
            Kind.CHANGED, PseudoClass.getPseudoClass("changed"),
            Kind.REMOVED, PseudoClass.getPseudoClass("removed"),
            Kind.ADDED, PseudoClass.getPseudoClass("added"));

    // Rows above the first difference that show where it is
    private static final int CONTEXT_ROWS = 3;

    private final CompareViewModel viewModel;

    @FXML
    private DialogPane compareRoot;

    @FXML
    private TableView<Row> rowsTableView;
    @FXML
    private TableColumn<Row, Integer> diskNumberColumn;
    @FXML
    private TableColumn<Row, String> diskColumn;
    @FXML
    private TableColumn<Row, String> kindColumn;
    @FXML
    private TableColumn<Row, Integer> sourceNumberColumn;
    @FXML
    private TableColumn<Row, String> sourceColumn;

    /// Creates a new controller instance.
    ///
    /// @param viewModel the view model with the compared texts
    CompareController(final CompareViewModel viewModel) {
        this.viewModel = requireNonNull(viewModel);
    }

    @FXML
    private void initialize() {
        configureColumn(this.diskNumberColumn, Row::oldLine, line -> Integer.valueOf(line.number()));
        configureColumn(this.diskColumn, Row::oldLine, Line::text);
        configureColumn(this.kindColumn, Row::kind, CompareController::toSign);
        configureColumn(this.sourceNumberColumn, Row::newLine, line -> Integer.valueOf(line.number()));
        configureColumn(this.sourceColumn, Row::newLine, Line::text);
        this.rowsTableView.setRowFactory(_ -> createRow());
        this.rowsTableView.setItems(FXCollections.observableList(this.viewModel.getRows()));
    }

    private static <P, V> void configureColumn(final TableColumn<Row, V> column, final Function<Row, P> toPart,
            final Function<P, V> toValue) {
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(toPart.apply(cell.getValue())).map(toValue));
    }

    private static String toSign(final Kind kind) {
        return switch (kind) {
            case EQUAL -> "";
            case CHANGED -> "≠";
            case REMOVED -> "−";
            case ADDED -> "+";
        };
    }

    private static TableRow<Row> createRow() {
        final var tableRow = new TableRow<Row>();
        tableRow.itemProperty().subscribe(row -> PSEUDO_CLASSES.forEach((kind, pseudoClass) ->
                tableRow.pseudoClassStateChanged(pseudoClass, row != null && row.kind() == kind)));
        return tableRow;
    }

    void showFirstDifference() {
        this.rowsTableView.scrollTo(Math.max(0, this.viewModel.getFirstDifference() - CONTEXT_ROWS));
    }

    /// {@return the dialog pane}
    DialogPane getRoot() {
        return this.compareRoot;
    }

    /// {@return the view model associated with this controller}
    CompareViewModel getViewModel() {
        return this.viewModel;
    }
}
