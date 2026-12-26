package name.ulbricht.dlx.ui.view.compare;

import java.util.List;

import name.ulbricht.dlx.util.TextComparison;
import name.ulbricht.dlx.util.TextComparison.Kind;
import name.ulbricht.dlx.util.TextComparison.Row;

/// View model for the compare dialog.
public final class CompareViewModel {

    private final List<Row> rows;

    /// Creates a new instance and compares the texts.
    ///
    /// @param disk   the content of the file
    /// @param source the source of the editor
    CompareViewModel(final String disk, final String source) {
        this.rows = TextComparison.compare(disk, source);
    }

    /// {@return all lines, with those of the file as the old ones}
    public List<Row> getRows() {
        return this.rows;
    }

    /// {@return the index of the first row with a difference, or -1 if there is none}
    public int getFirstDifference() {
        for (var i = 0; i < this.rows.size(); i++) {
            if (this.rows.get(i).kind() != Kind.EQUAL) {
                return i;
            }
        }
        return -1;
    }
}
