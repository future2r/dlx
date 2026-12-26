package name.ulbricht.dlx.ui.view.quickopen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import name.ulbricht.dlx.io.FolderLinks;
import name.ulbricht.dlx.ui.i18n.Messages;

@DisplayName("Quick open view model")
final class QuickOpenViewModelTest {

    @TempDir
    private Path dir;
    private QuickOpenViewModel viewModel;

    @BeforeEach
    void setUp() {
        this.viewModel = new QuickOpenViewModel(Runnable::run);
        this.viewModel.setReader(Runnable::run);
    }

    @ParameterizedTest
    @CsvSource({
        "'', 'tomato.asm,domain.s,Main.s'", "MA, 'Main.s,tomato.asm,domain.s'", "' main.s ', 'Main.s,domain.s'",
        "lib, tomato.asm", "lib/tom, tomato.asm", "'lib\\tom', tomato.asm", "notes, ''" })
    @DisplayName("names that start with the text come first, then other names, then paths")
    void ranks(final String query, final String names) throws IOException {
        write("Main.s");
        write("domain.s");
        write("lib/tomato.asm");
        write("notes.txt");
        this.viewModel.load(this.dir, List.of());

        this.viewModel.setQuery(query);

        final var found = this.viewModel.getItems().stream().map(QuickOpenItem::name).toList();
        final var expected = names.isEmpty() ? List.of() : List.of(names.split(","));
        assertEquals(expected, found);
    }

    @Test
    @DisplayName("recent files come first, but only once, and are offered before the folder was read")
    void recentFiles() throws IOException {
        final var main = write("main.s");
        final var part = write("lib/part.s");
        final var other = this.dir.resolveSibling("elsewhere").resolve("other.s");
        final Queue<Runnable> tasks = new ArrayDeque<>();
        this.viewModel.setReader(tasks::add);

        this.viewModel.load(this.dir, List.of(main, other));
        assertEquals(List.of(main, other), files());
        assertEquals(Messages.getString("quickOpen.reading.text"), this.viewModel.getStatus());

        tasks.remove().run();
        assertEquals(List.of(main, other, part), files());
        assertEquals("", this.viewModel.getStatus());
        assertEquals(List.of("", other.getParent().toString(), "lib"),
                this.viewModel.getItems().stream().map(QuickOpenItem::location).toList());
    }

    @Test
    @DisplayName("without a folder, only the recent files are offered")
    void withoutFolder() {
        final var file = this.dir.resolve("main.s");
        this.viewModel.load(null, List.of(file));

        assertEquals(List.of(file), files());
        assertEquals("", this.viewModel.getStatus());
    }

    @Test
    @DisplayName("folders that link to each other offer every file once")
    void links() throws Exception {
        write("a/one.s");
        write("b/two.s");
        FolderLinks.create(this.dir.resolve("a/toB"), this.dir.resolve("b"));
        FolderLinks.create(this.dir.resolve("b/toA"), this.dir.resolve("a"));

        this.viewModel.load(this.dir, List.of());

        assertEquals(2, files().size());
    }

    @Test
    @DisplayName("nothing is shown any more after the dialog was closed")
    void cancel() throws IOException {
        write("main.s");
        final Queue<Runnable> tasks = new ArrayDeque<>();
        this.viewModel.setReader(tasks::add);
        this.viewModel.load(this.dir, List.of());

        this.viewModel.cancel();
        tasks.remove().run();

        assertEquals(List.of(), files());
    }

    private List<Path> files() {
        return this.viewModel.getItems().stream().map(QuickOpenItem::file).toList();
    }

    private Path write(final String name) throws IOException {
        final var file = this.dir.resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, "");
    }
}
