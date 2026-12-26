package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import javafx.beans.NamedArg;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.TreeItem;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.util.TextSearch;

/// View model for the search view. Manages the tree with the matches of the last search, grouped by
/// file.
public final class SearchViewModel {

    private final TreeItem<SearchItem> root = new TreeItem<>();
    private final ReadOnlyStringWrapper status = new ReadOnlyStringWrapper("");

    private final Executor uiExecutor;
    private Executor searcher = task -> Thread.ofPlatform().daemon().name("file-searcher").start(task);
    // The number of the last search; an older one that is still running is useless
    private final AtomicInteger current = new AtomicInteger();

    /// Creates a new instance without matches.
    ///
    /// @param uiExecutor the executor to use for UI updates, must not be `null`
    public SearchViewModel(@NamedArg("uiExecutor") final Executor uiExecutor) {
        this.uiExecutor = requireNonNull(uiExecutor);
    }

    /// Sets the executor that runs the searches. By default, every search gets a thread of its own,
    /// so that one that waits for a drive without a connection blocks no other.
    void setSearcher(final Executor executor) {
        this.searcher = requireNonNull(executor);
    }

    /// {@return the invisible root item of the tree}
    TreeItem<SearchItem> getRoot() {
        return this.root;
    }

    /// {@return a read-only property with the state or the outcome of the last search}
    public ReadOnlyStringProperty statusProperty() {
        return this.status.getReadOnlyProperty();
    }

    /// {@return the state or the outcome of the last search}
    public String getStatus() {
        return statusProperty().get();
    }

    /// Starts a search, which takes the place of the last one.
    ///
    /// @param search      what to find
    /// @param folder      the folder to search, or `null` for none
    /// @param openSources the texts of the open editors
    void search(final TextSearch search, final Path folder, final List<OpenSource> openSources) {
        cancel();
        this.root.getChildren().clear();
        if (search.text().isEmpty()) {
            this.status.set("");
            return;
        }

        final var number = this.current.get();
        this.status.set(Messages.getString("search.running.text"));
        final var fileSearch = new FileSearch(search, folder, openSources, () -> this.current.get() != number);
        this.searcher.execute(() -> {
            final var outcome = fileSearch.run();
            this.uiExecutor.execute(() -> {
                if (this.current.get() == number) {
                    show(outcome);
                }
            });
        });
    }

    /// Stops the running search, if there is one.
    void cancel() {
        this.current.incrementAndGet();
    }

    private void show(final FileSearch.Outcome outcome) {
        this.root.getChildren().setAll(outcome.results().stream().map(SearchViewModel::createItem).toList());

        final String text;
        if (outcome.matchCount() == 0) {
            text = Messages.getString("find.none.text");
        } else {
            text = Messages.getString(outcome.complete() ? "find.count.text" : "search.incomplete.text")
                    .formatted(outcome.matchCount());
        }
        this.status.set(outcome.unreadable() == 0 ? text
                : text + Messages.getString("search.unreadable.text").formatted(outcome.unreadable()));
    }

    private static TreeItem<SearchItem> createItem(final SearchResult result) {
        final var item = new TreeItem<>(new SearchItem(result, null));
        item.getChildren().setAll(result.matches().stream()
                .map(match -> new TreeItem<>(new SearchItem(result, match))).toList());
        item.setExpanded(true);
        return item;
    }
}
