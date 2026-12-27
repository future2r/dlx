package name.ulbricht.dlx.ui.view.reference;

import java.util.Locale;
import java.util.stream.Stream;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.TreeItem;
import name.ulbricht.dlx.asm.Directive;
import name.ulbricht.dlx.asm.Instruction;
import name.ulbricht.dlx.ui.i18n.Messages;

/// View model for the reference view. Holds the filter text, builds the
/// reference tree, and computes the detail text for the currently selected item.
public final class ReferenceViewModel {

    private final StringProperty filterText = new SimpleStringProperty("");
    private final ObservableList<TreeItem<ReferenceItem>> modifiableTreeItems = FXCollections.observableArrayList();
    private final ReadOnlyListWrapper<TreeItem<ReferenceItem>> treeItems = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(this.modifiableTreeItems));
    private final ObjectProperty<TreeItem<ReferenceItem>> selectedItem = new SimpleObjectProperty<>();
    private final ReadOnlyStringWrapper detailText = new ReadOnlyStringWrapper("");

    /// Creates a new reference view model instance.
    public ReferenceViewModel() {
        this.filterText.subscribe(this::rebuildTreeItems);
        this.selectedItem.subscribe(item -> this.detailText.set(formatDetail(item)));
        rebuildTreeItems(this.filterText.get());
    }

    /// {@return the filter text property bound to the search field}
    public StringProperty filterTextProperty() {
        return this.filterText;
    }

    /// {@return the current filter text}
    public String getFilterText() {
        return this.filterText.get();
    }

    /// {@return a read-only property with the tree items for the reference tree}
    public ReadOnlyListProperty<TreeItem<ReferenceItem>> treeItemsProperty() {
        return this.treeItems.getReadOnlyProperty();
    }

    /// {@return the current tree items}
    public ObservableList<TreeItem<ReferenceItem>> getTreeItems() {
        return treeItemsProperty().get();
    }

    /// {@return the selected item property}
    public ObjectProperty<TreeItem<ReferenceItem>> selectedItemProperty() {
        return this.selectedItem;
    }

    /// {@return a read-only property with the formatted detail text for the
    /// currently selected item}
    public ReadOnlyStringProperty detailTextProperty() {
        return this.detailText.getReadOnlyProperty();
    }

    private void rebuildTreeItems(final String filter) {
        final var normalizedFilter = filter == null ? "" : filter.strip().toLowerCase(Locale.ROOT);

        this.modifiableTreeItems.setAll(Stream.of(
                buildInstructionsNode(normalizedFilter),
                buildDirectivesNode(normalizedFilter),
                buildRegistersNode(normalizedFilter))
                .filter(node -> !node.isLeaf()).toList());
    }

    private static TreeItem<ReferenceItem> buildInstructionsNode(final String filter) {
        return createNode(new ReferenceItem.TopCategory("reference.category.instructions"),
                Stream.of(InstructionCategory.values())
                        .map(category -> createNode(new ReferenceItem.InstructionGroup(category),
                                category.instructions().stream()
                                        .filter(instruction -> matches(instruction, filter))
                                        .map(ReferenceItem.InstructionEntry::new).map(TreeItem::new)))
                        .filter(group -> !group.isLeaf()));
    }

    private static TreeItem<ReferenceItem> buildDirectivesNode(final String filter) {
        return createNode(new ReferenceItem.TopCategory("reference.category.directives"),
                Stream.of(DirectiveCategory.values())
                        .map(category -> createNode(new ReferenceItem.DirectiveGroup(category),
                                category.directives().stream()
                                        .filter(directive -> matches(directive, filter))
                                        .map(ReferenceItem.DirectiveEntry::new).map(TreeItem::new)))
                        .filter(group -> !group.isLeaf()));
    }

    private static TreeItem<ReferenceItem> buildRegistersNode(final String filter) {
        return createNode(new ReferenceItem.TopCategory("reference.category.registers"),
                Stream.of(RegisterConvention.values())
                        .filter(register -> matches(register, filter))
                        .map(ReferenceItem.RegisterEntry::new).map(TreeItem::new));
    }

    private static TreeItem<ReferenceItem> createNode(final ReferenceItem item,
            final Stream<TreeItem<ReferenceItem>> children) {
        final var node = new TreeItem<>(item);
        node.setExpanded(true);
        node.getChildren().setAll(children.toList());
        return node;
    }

    private static boolean matches(final Instruction instruction, final String filter) {
        return matches(instruction.mnemonic(),
                "reference.instruction." + instruction.mnemonic() + ".description", filter);
    }

    private static boolean matches(final Directive directive, final String filter) {
        return matches(directive.directiveName(),
                "reference.directive." + directive.directiveName() + ".description", filter);
    }

    private static boolean matches(final RegisterConvention register, final String filter) {
        return matches(register.displayName().toLowerCase(Locale.ROOT),
                "reference.register." + register.name().toLowerCase(Locale.ROOT) + ".purpose", filter);
    }

    private static boolean matches(final String name, final String descriptionKey, final String filter) {
        return name.contains(filter) || Messages.getOptionalString(descriptionKey)
                .filter(text -> text.toLowerCase(Locale.ROOT).contains(filter)).isPresent();
    }

    private static String formatDetail(final TreeItem<ReferenceItem> item) {
        if (item == null) {
            return "";
        }
        return switch (item.getValue()) {
            case final ReferenceItem.InstructionEntry entry -> formatInstructionDetail(entry);
            case final ReferenceItem.DirectiveEntry entry -> formatDirectiveDetail(entry);
            case final ReferenceItem.RegisterEntry entry -> formatRegisterDetail(entry);
            case ReferenceItem.TopCategory _, ReferenceItem.InstructionGroup _, ReferenceItem.DirectiveGroup _ ->
                "";
        };
    }

    private static String formatInstructionDetail(final ReferenceItem.InstructionEntry entry) {
        final var instruction = entry.instruction();
        final var prefix = "reference.instruction." + instruction.mnemonic();
        final var sb = new StringBuilder();

        appendSection(sb, "reference.detail.description", prefix + ".description");
        appendSection(sb, "reference.detail.syntax", prefix + ".syntax");
        appendSection(sb, "reference.detail.operation", prefix + ".operation");
        appendSection(sb, "reference.detail.encoding", "reference.operandFormat." + instruction.format().name());
        appendSection(sb, "reference.detail.example", prefix + ".example");

        return sb.toString();
    }

    private static String formatDirectiveDetail(final ReferenceItem.DirectiveEntry entry) {
        final var directive = entry.directive();
        final var prefix = "reference.directive." + directive.directiveName();
        final var sb = new StringBuilder();

        appendSection(sb, "reference.detail.description", prefix + ".description");
        appendSection(sb, "reference.detail.example", prefix + ".example");

        return sb.toString();
    }

    private static String formatRegisterDetail(final ReferenceItem.RegisterEntry entry) {
        final var register = entry.register();
        final var prefix = "reference.register." + register.name().toLowerCase(Locale.ROOT);
        final var sb = new StringBuilder();

        appendSection(sb, "reference.detail.purpose", prefix + ".purpose");
        appendSection(sb, "reference.detail.notes", prefix + ".notes");

        return sb.toString();
    }

    private static void appendSection(final StringBuilder sb, final String labelKey,
            final String valueKey) {
        final var label = Messages.getOptionalString(labelKey);
        final var value = Messages.getOptionalString(valueKey);
        if (label.isPresent() && value.isPresent()) {
            sb.append(label.get()).append('\n').append(value.get()).append("\n\n");
        }
    }
}
