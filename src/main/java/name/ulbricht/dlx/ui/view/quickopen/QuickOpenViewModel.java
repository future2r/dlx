package name.ulbricht.dlx.ui.view.quickopen;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import javafx.beans.NamedArg;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import name.ulbricht.dlx.io.SourceFolder;
import name.ulbricht.dlx.ui.i18n.Messages;

/// View model for the quick open dialog. Offers the recent files and all source files of the open
/// folder that match the text the user entered.
public final class QuickOpenViewModel {

    private static final System.Logger LOG = System.getLogger(QuickOpenViewModel.class.getName());

    /// A large folder shows what was found so far at this interval.
    private static final long INTERVAL_NANOS = 200_000_000;

    private final ReadOnlyObjectWrapper<List<QuickOpenItem>> items = new ReadOnlyObjectWrapper<>(List.of());
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper("");

    private final Executor uiExecutor;
    private Executor reader = task -> Thread.ofPlatform().daemon().name("file-finder").start(task);

    // All files in the order they are offered: the recent ones first
    private final Map<Path, QuickOpenItem> files = new LinkedHashMap<>();
    private String query = "";
    private volatile boolean cancelled;

    /// Creates a new instance without files.
    ///
    /// @param uiExecutor the executor to use for UI updates, must not be `null`
    public QuickOpenViewModel(@NamedArg("uiExecutor") final Executor uiExecutor) {
        this.uiExecutor = requireNonNull(uiExecutor);
    }

    /// Sets the executor that reads the folder. By default, it gets a thread of its own.
    void setReader(final Executor executor) {
        this.reader = requireNonNull(executor);
    }

    /// {@return a read-only property with the files that match, the best ones first}
    ReadOnlyObjectProperty<List<QuickOpenItem>> itemsProperty() {
        return this.items.getReadOnlyProperty();
    }

    /// {@return the files that match, the best ones first}
    List<QuickOpenItem> getItems() {
        return itemsProperty().get();
    }

    /// {@return a read-only property with a text while the folder is being read; otherwise it is empty}
    public ReadOnlyStringProperty statusProperty() {
        return this.status.getReadOnlyProperty();
    }

    /// {@return a text while the folder is being read; otherwise it is empty}
    public String getStatus() {
        return statusProperty().get();
    }

    /// Offers the recent files at once and the files of the folder as soon as they are found.
    ///
    /// @param folder      the open folder, or `null` for none
    /// @param recentFiles the recent files, which are not checked for existence
    void load(final Path folder, final List<Path> recentFiles) {
        // Both can come from different sources, but must be equal for the same file
        final var root = folder == null ? null : folder.toAbsolutePath().normalize();
        final var recent = recentFiles.stream().map(file -> file.toAbsolutePath().normalize()).toList();
        add(recent, root, root == null);
        if (root != null) {
            this.reader.execute(() -> read(root));
        }
    }

    private void read(final Path folder) {
        final var found = new ArrayList<Path>();
        final var published = new long[] { System.nanoTime() };
        SourceFolder.walk(folder, () -> this.cancelled, (file, _) -> {
            found.add(file);
            if (System.nanoTime() - published[0] > INTERVAL_NANOS) {
                publish(found, folder, false);
                found.clear();
                published[0] = System.nanoTime();
            }
        }, (path, ex) -> LOG.log(System.Logger.Level.DEBUG, "Cannot read " + path, ex));
        publish(found, folder, true);
    }

    private void publish(final List<Path> found, final Path folder, final boolean complete) {
        final var copy = List.copyOf(found);
        this.uiExecutor.execute(() -> {
            if (!this.cancelled) {
                add(copy, folder, complete);
            }
        });
    }

    private void add(final List<Path> found, final Path folder, final boolean complete) {
        found.forEach(file -> this.files.putIfAbsent(file, QuickOpenItem.of(file, folder)));
        update();
        this.status.set(complete ? "" : Messages.getString("quickOpen.reading.text"));
    }

    /// Changes the text to look for.
    ///
    /// @param text a part of the name or path; an empty text matches all files
    void setQuery(final String text) {
        this.query = requireNonNull(text);
        update();
    }

    /// Stops reading the folder.
    void cancel() {
        this.cancelled = true;
    }

    private void update() {
        // The order of files with the same rank stays
        this.items.set(this.files.values().stream()
                .filter(item -> item.rank(this.query) != QuickOpenItem.NO_MATCH)
                .sorted(Comparator.comparingInt(item -> item.rank(this.query)))
                .toList());
    }
}
