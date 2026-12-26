package name.ulbricht.dlx.ui.view.search;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import name.ulbricht.dlx.io.FolderLinks;
import name.ulbricht.dlx.io.SourceFile;
import name.ulbricht.dlx.ui.i18n.Messages;
import name.ulbricht.dlx.util.TextSearch;

@DisplayName("Search view model")
final class SearchViewModelTest {

    @TempDir
    private Path dir;
    private SearchViewModel viewModel;

    @BeforeEach
    void setUp() {
        this.viewModel = new SearchViewModel(Runnable::run);
        this.viewModel.setSearcher(Runnable::run);
    }

    @Test
    @DisplayName("finds matches in the folder and its subfolders, but only in source files")
    void folder() throws IOException {
        write("main.s", "add r1\n\n\tADD r2 ; add\n");
        write("lib/part.asm", "add\n");
        write("lib/other.s", "sub\n");
        write("notes.txt", "add\n");
        write(".git/hidden.s", "add\n");

        search("add");

        assertEquals(List.of(Path.of("lib", "part.asm") + " 1: add", "main.s 1: add r1", "main.s 3: ADD r2 ; add",
                "main.s 3: ADD r2 ; add"), found());
        assertEquals(Messages.getString("find.count.text").formatted(4), this.viewModel.getStatus());

        search("nothing");
        assertEquals(List.of(), found());
        assertEquals(Messages.getString("find.none.text"), this.viewModel.getStatus());

        search("");
        assertEquals("", this.viewModel.getStatus());
    }

    @Test
    @DisplayName("the text of an editor takes the place of its file, and editors outside of the folder come last")
    void openSources() throws IOException {
        final var file = write("main.s", "old\n");
        final var other = this.dir.resolve("other.s").toAbsolutePath();
        final var sources = List.of(open("Untitled", null, "new 1\n"), open("other.s", other, "new 2\n"),
                open("main.s", SourceFile.canonicalPath(file), "new 3\n"));

        this.viewModel.search(new TextSearch("new", false, false), this.dir, sources);
        assertEquals(List.of("main.s 1: new 3", "Untitled 1: new 1", other + " 1: new 2"), found());

        this.viewModel.search(new TextSearch("old", false, false), this.dir, sources);
        assertEquals(List.of(), found());

        this.viewModel.search(new TextSearch("new 1", false, false), null, sources);
        assertEquals(List.of("Untitled 1: new 1"), found());
    }

    @Test
    @DisplayName("folders that link to each other are searched only once")
    void links() throws Exception {
        write("a/one.s", "add\n");
        write("b/two.s", "add\n");
        FolderLinks.create(this.dir.resolve("a/toB"), this.dir.resolve("b"));
        FolderLinks.create(this.dir.resolve("b/toA"), this.dir.resolve("a"));

        search("add");

        assertEquals(2, found().size());
    }

    @Test
    @DisplayName("files that cannot be read are counted")
    void unreadable() throws IOException {
        write("main.s", "add\n");
        Files.write(this.dir.resolve("latin.s"), new byte[] { (byte) 0xFC });

        search("add");
        assertEquals(1, found().size());
        assertEquals(Messages.getString("find.count.text").formatted(1)
                + Messages.getString("search.unreadable.text").formatted(1), this.viewModel.getStatus());

        this.viewModel.search(new TextSearch("add", false, false), this.dir.resolve("missing"), List.of());
        assertEquals(Messages.getString("find.none.text") + Messages.getString("search.unreadable.text").formatted(1),
                this.viewModel.getStatus());
    }

    @Test
    @DisplayName("the number of matches is limited, and long lines are cut")
    void limits() throws IOException {
        write("a.s", "add\n".repeat(FileSearch.MAX_MATCHES - 1));
        write("b.s", "add" + "x".repeat(1000) + "\n");
        search("add");
        assertEquals(Messages.getString("find.count.text").formatted(FileSearch.MAX_MATCHES),
                this.viewModel.getStatus());
        assertEquals("b.s 1: add" + "x".repeat(197) + "…", found().getLast());

        write("c.s", "add\n");
        search("add");
        assertEquals(FileSearch.MAX_MATCHES, found().size());
        assertEquals(Messages.getString("search.incomplete.text").formatted(FileSearch.MAX_MATCHES),
                this.viewModel.getStatus());
    }

    @Test
    @DisplayName("only the last search shows its matches")
    void overtaken() throws IOException {
        write("main.s", "one\ntwo\n");
        final Queue<Runnable> tasks = new ArrayDeque<>();
        this.viewModel.setSearcher(tasks::add);

        search("one");
        search("two");
        assertEquals(Messages.getString("search.running.text"), this.viewModel.getStatus());
        final var first = tasks.remove();
        tasks.remove().run();
        first.run();
        assertEquals(List.of("main.s 2: two"), found());

        search("one");
        this.viewModel.cancel();
        tasks.remove().run();
        assertEquals(List.of(), found());
    }

    private void search(final String text) {
        this.viewModel.search(new TextSearch(text, false, false), this.dir, List.of());
    }

    private Path write(final String name, final String source) throws IOException {
        final var file = this.dir.resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, source);
    }

    private static OpenSource open(final String name, final Path canonical, final String source) {
        return new OpenSource(UUID.randomUUID(), name, canonical, source);
    }

    /// {@return the matches in the order of the tree, each with its file and line}
    private List<String> found() {
        final var found = new ArrayList<String>();
        for (final var file : this.viewModel.getRoot().getChildren()) {
            for (final var item : file.getChildren()) {
                final var match = item.getValue().match();
                found.add(item.getValue().result().name() + " " + match.position().displayLine() + ": "
                        + match.line());
            }
        }
        return found;
    }
}
