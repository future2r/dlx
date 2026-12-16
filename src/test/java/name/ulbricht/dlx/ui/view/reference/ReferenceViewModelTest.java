package name.ulbricht.dlx.ui.view.reference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import javafx.scene.control.TreeItem;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.asm.Directive;
import name.ulbricht.dlx.asm.Instruction;
import name.ulbricht.dlx.ui.i18n.Messages;

@DisplayName("Reference view model")
final class ReferenceViewModelTest {

    private final ReferenceViewModel viewModel = new ReferenceViewModel();

    @Test
    @DisplayName("shows every instruction, directive and register without a filter")
    void noFilter() {
        assertEquals(Instruction.values().length + Directive.values().length + RegisterConvention.values().length,
                leaves().size());
    }

    @Test
    @DisplayName("finds names and descriptions, ignoring case and surrounding spaces")
    void filter() {
        this.viewModel.filterTextProperty().set(" SLTI ");
        assertEquals(List.of("slti"), leaves());

        final var description = Messages.getString("reference.instruction.trap.description");
        this.viewModel.filterTextProperty().set(description.toUpperCase(Locale.ROOT));
        assertEquals(List.of("trap"), leaves());

        this.viewModel.filterTextProperty().set("no such entry");
        assertEquals(List.of(), this.viewModel.getTreeItems());
    }

    @Test
    @DisplayName("shows the details of the selected entry")
    void details() {
        this.viewModel.filterTextProperty().set("slti");
        this.viewModel.selectedItemProperty().set(entries().findFirst().orElseThrow());

        final var text = this.viewModel.detailTextProperty().get();
        for (final var part : List.of("description", "syntax", "operation", "example")) {
            final var expected = Messages.getString("reference.detail." + part) + "\n"
                    + Messages.getString("reference.instruction.slti." + part) + "\n\n";
            assertTrue(text.contains(expected), text);
        }

        this.viewModel.selectedItemProperty().set(null);
        assertEquals("", this.viewModel.detailTextProperty().get());
    }

    private List<String> leaves() {
        return entries().map(item -> item.getValue().label()).toList();
    }

    private Stream<TreeItem<ReferenceItem>> entries() {
        return this.viewModel.getTreeItems().stream().flatMap(ReferenceViewModelTest::entries);
    }

    private static Stream<TreeItem<ReferenceItem>> entries(final TreeItem<ReferenceItem> item) {
        return item.isLeaf() ? Stream.of(item) : item.getChildren().stream().flatMap(ReferenceViewModelTest::entries);
    }
}
