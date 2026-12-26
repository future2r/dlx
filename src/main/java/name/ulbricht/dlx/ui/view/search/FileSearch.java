package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.io.SourceFolder;
import name.ulbricht.dlx.util.TextSearch;

/// A single search in the source files of a folder and its subfolders and in the open editors. The
/// text of an editor takes the place of its file.
final class FileSearch {

    private static final System.Logger LOG = System.getLogger(FileSearch.class.getName());

    /// More matches than this help nobody, but take a long time to show.
    static final int MAX_MATCHES = 1000;

    private static final int MAX_LINE_LENGTH = 200;

    /// What a search has found.
    ///
    /// @param results    the files and editors with matches
    /// @param matchCount the number of all matches
    /// @param complete   whether there are no more matches than these
    /// @param unreadable the number of files and folders that could not be read
    record Outcome(List<SearchResult> results, int matchCount, boolean complete, int unreadable) {

        /// Copies the list.
        Outcome {
            results = List.copyOf(results);
        }
    }

    private final TextSearch search;
    private final Path folder;
    private final List<OpenSource> openSources;
    private final BooleanSupplier cancelled;

    // Canonical paths, because links can lead to the same file or folder again
    private final Set<Path> visited = new HashSet<>();
    private final List<SearchResult> results = new ArrayList<>();
    private int matchCount;
    private boolean complete = true;
    private int unreadable;

    /// Creates a search.
    ///
    /// @param search      what to find
    /// @param folder      the folder to search, or `null` for none
    /// @param openSources the texts of the open editors
    /// @param cancelled   tells whether nobody waits for the outcome any more
    FileSearch(final TextSearch search, final Path folder, final List<OpenSource> openSources,
            final BooleanSupplier cancelled) {
        this.search = requireNonNull(search);
        this.folder = folder;
        this.openSources = List.copyOf(openSources);
        this.cancelled = requireNonNull(cancelled);
    }

    /// Runs the search, which reads all files that are not open.
    Outcome run() {
        if (this.folder != null) {
            searchFolder(this.folder);
        }
        for (final var open : this.openSources) {
            if (open.canonical() == null || !this.visited.contains(open.canonical())) {
                searchSource(open.editorId(), open.canonical(),
                        open.canonical() == null ? open.name() : open.canonical().toString(), open.source());
            }
        }
        return new Outcome(this.results, this.matchCount, this.complete, this.unreadable);
    }

    private boolean isFinished() {
        return !this.complete || this.cancelled.getAsBoolean();
    }

    private void searchFolder(final Path path) {
        if (isFinished() || !this.visited.add(SourceFile.canonicalPath(path))) {
            return;
        }
        final List<SourceFolder.Entry> entries;
        try {
            entries = SourceFolder.list(path);
        } catch (final IOException ex) {
            skip(path, ex);
            return;
        }
        for (final var entry : entries) {
            if (entry.folder()) {
                searchFolder(entry.path());
            } else {
                searchFile(entry.path());
            }
        }
    }

    private void searchFile(final Path file) {
        if (isFinished()) {
            return;
        }
        final var canonical = SourceFile.canonicalPath(file);
        if (!this.visited.add(canonical)) {
            return;
        }
        final var name = this.folder.relativize(file).toString();
        final var open = this.openSources.stream().filter(source -> canonical.equals(source.canonical())).findFirst();
        if (open.isPresent()) {
            searchSource(open.get().editorId(), file, name, open.get().source());
            return;
        }
        try {
            searchSource(null, file, name, SourceFile.read(file));
        } catch (final IOException ex) {
            skip(file, ex);
        }
    }

    private void skip(final Path path, final IOException ex) {
        LOG.log(System.Logger.Level.DEBUG, "Cannot search " + path, ex);
        this.unreadable++;
    }

    private void searchSource(final UUID editorId, final Path file, final String name,
            final String source) {
        if (isFinished()) {
            return;
        }
        final var positions = this.search.matches(source);
        if (positions.isEmpty()) {
            return;
        }
        final var rest = MAX_MATCHES - this.matchCount;
        this.complete = positions.size() <= rest;
        final var lines = source.lines().toList();
        final var matches = positions.stream().limit(rest)
                .map(position -> new SearchResult.Match(position, shorten(lines.get(position.line())))).toList();
        if (!matches.isEmpty()) {
            this.matchCount += matches.size();
            this.results.add(new SearchResult(editorId, file, name, matches));
        }
    }

    private static String shorten(final String line) {
        final var text = line.strip().replace('\t', ' ');
        return text.length() > MAX_LINE_LENGTH ? text.substring(0, MAX_LINE_LENGTH) + "…" : text;
    }
}
