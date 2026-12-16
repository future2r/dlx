package name.ulbricht.dlx.ui.scene.layout;

/// Container class that holds an index. This can be used as an utility to
/// increment an index in FXML files, e.g. for the row or column index of
/// a GridPane.
public final class Index {

    private int value;

    /// Creates a new instance with the value `0`.
    public Index() {
    }

    /// {@return the current index} The initial value is `0`.
    public int getCurr() {
        return this.value;
    }

    /// {@return increments the index by `1` and returns the new index}
    public int getNext() {
        return ++this.value;
    }
}
