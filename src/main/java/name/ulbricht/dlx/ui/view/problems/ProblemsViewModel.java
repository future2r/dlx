package name.ulbricht.dlx.ui.view.problems;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.scene.control.TreeItem;
import javafx.util.Subscription;
import name.ulbricht.dlx.io.SourceFile;

/// View model for the problems view. Manages a tree of problem items grouped by
/// file.
///
/// A file can have several source origins: its own editor and every program that
/// includes it. Each of them may find different problems, so the group of the
/// file shows the problems of all of them, but equal ones only once.
public final class ProblemsViewModel {

    private final TreeItem<ProblemItem> root = new TreeItem<>();
    private final ReadOnlyIntegerWrapper totalProblemsCount = new ReadOnlyIntegerWrapper();
    private final List<SourceGroup> groups = new ArrayList<>();

    /// Creates a new problems view model instance.
    public ProblemsViewModel() {
    }

    /// {@return the invisible root tree item}
    public TreeItem<ProblemItem> getRoot() {
        return this.root;
    }

    /// {@return a read-only property representing the total number of problems shown}
    public ReadOnlyIntegerProperty totalProblemsCountProperty() {
        return this.totalProblemsCount.getReadOnlyProperty();
    }

    /// {@return the total number of problems shown}
    public int getTotalProblemsCount() {
        return totalProblemsCountProperty().get();
    }

    /// Adds a source origin to be tracked. Adds it to the group of its file, shows
    /// its current diagnostics, and subscribes to future invalidations.
    ///
    /// @param source the source origin to add
    void addSource(final SourceOrigin source) {
        requireNonNull(source);
        if (findGroup(source).isPresent()) {
            return;
        }

        final var key = groupKey(source);
        final var group = this.groups.stream().filter(g -> g.key.equals(key)).findFirst().orElseGet(() -> {
            final var newGroup = new SourceGroup(key);
            this.groups.add(newGroup);
            return newGroup;
        });

        // List-content changes propagate to the property
        group.sources.put(source, source.diagnosticsProperty().subscribe(() -> rebuildGroup(group)));
        rebuildGroup(group);
    }

    /// Removes a source origin from tracking. Unsubscribes from its diagnostics and
    /// removes its problems.
    ///
    /// @param source the source origin to remove
    void removeSource(final SourceOrigin source) {
        requireNonNull(source);
        findGroup(source).ifPresent(group -> {
            group.sources.remove(source).unsubscribe();
            rebuildGroup(group);
            if (group.sources.isEmpty()) {
                this.groups.remove(group);
            }
        });
    }

    /// Disposes of the view model and releases all resources.
    void dispose() {
        this.groups.forEach(group -> group.sources.values().forEach(Subscription::unsubscribe));
        this.groups.clear();
        this.root.getChildren().clear();
        this.totalProblemsCount.set(0);
    }

    private Optional<SourceGroup> findGroup(final SourceOrigin source) {
        return this.groups.stream().filter(group -> group.sources.containsKey(source)).findFirst();
    }

    private static Object groupKey(final SourceOrigin source) {
        return source.path().<Object>map(SourceFile::canonicalPath).orElse(source.id());
    }

    private void rebuildGroup(final SourceGroup group) {
        final var items = new ArrayList<TreeItem<ProblemItem>>();
        final var known = new HashSet<List<Object>>();
        for (final var source : group.sources.keySet()) {
            for (final var diagnostic : source.diagnosticsProperty().get()) {
                // The source ID differs between the editor of a file and the programs that include it
                if (known.add(List.of(diagnostic.stage(), diagnostic.severity(), diagnostic.pos(),
                        diagnostic.message()))) {
                    items.add(new TreeItem<>(new DiagnosticItem(diagnostic, source)));
                }
            }
        }
        group.treeItem.getChildren().setAll(items);

        if (items.isEmpty()) {
            this.root.getChildren().remove(group.treeItem);
        } else {
            group.treeItem.setValue(new SourceOriginItem(group.sources.firstEntry().getKey(), items.size()));
            if (!this.root.getChildren().contains(group.treeItem)) {
                this.root.getChildren().add(group.treeItem);
            }
        }

        this.totalProblemsCount.set(this.groups.stream().mapToInt(g -> g.treeItem.getChildren().size()).sum());
    }

    private static final class SourceGroup {

        private final Object key;
        private final LinkedHashMap<SourceOrigin, Subscription> sources = new LinkedHashMap<>();
        private final TreeItem<ProblemItem> treeItem = new TreeItem<>();

        SourceGroup(final Object key) {
            this.key = key;
            this.treeItem.setExpanded(true);
        }
    }
}
