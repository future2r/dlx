package name.ulbricht.dlx.ui.view.preferences;

import static java.util.Objects.requireNonNull;

import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import javafx.beans.NamedArg;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyListProperty;
import javafx.beans.property.ReadOnlyListWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import name.ulbricht.dlx.config.EditorFont;
import name.ulbricht.dlx.config.MemorySize;
import name.ulbricht.dlx.config.ProcessorSpeed;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.ui.scene.Theme;

/// View model for the application preferences.
public final class PreferencesViewModel {

    private final ReadOnlyListWrapper<ProcessorSpeed> processorSpeeds = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(FXCollections.observableArrayList(ProcessorSpeed.values())));
    private final ObjectProperty<ProcessorSpeed> selectedProcessorSpeed = new SimpleObjectProperty<>();

    private final ReadOnlyListWrapper<MemorySize> memorySizes = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(FXCollections.observableArrayList(MemorySize.values())));
    private final ObjectProperty<MemorySize> selectedMemorySize = new SimpleObjectProperty<>();

    private final ReadOnlyListWrapper<Theme> themes = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(FXCollections.observableArrayList(Theme.values())));
    private final ObjectProperty<Theme> selectedTheme = new SimpleObjectProperty<>();

    private final ReadOnlyListWrapper<System.Logger.Level> logLevels = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(FXCollections.observableArrayList(System.Logger.Level.values())));
    private final ObjectProperty<System.Logger.Level> selectedLogLevel = new SimpleObjectProperty<>();

    private final ObservableList<String> modifiableFontFamilies = FXCollections.observableArrayList();
    private final ReadOnlyListWrapper<String> fontFamilies = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(this.modifiableFontFamilies));
    private final ObjectProperty<String> selectedFontFamily = new SimpleObjectProperty<>();

    private final ReadOnlyListWrapper<Integer> fontSizes = new ReadOnlyListWrapper<>(
            FXCollections.unmodifiableObservableList(FXCollections.observableArrayList(
                    IntStream.rangeClosed(EditorFont.MIN_SIZE, EditorFont.MAX_SIZE).boxed().toList())));
    private final ObjectProperty<Integer> selectedFontSize = new SimpleObjectProperty<>();

    private final BooleanProperty formatOnSave = new SimpleBooleanProperty();

    private final UserPreferences userPreferences;

    /// Creates a new instance.
    ///
    /// @param userPreferences the user preferences to edit, must not be `null`
    public PreferencesViewModel(@NamedArg("userPreferences") final UserPreferences userPreferences) {
        this.userPreferences = requireNonNull(userPreferences);

        this.selectedProcessorSpeed.set(this.userPreferences.getProcessorSpeed());
        this.selectedMemorySize.set(this.userPreferences.getMemorySize());
        this.formatOnSave.set(this.userPreferences.isFormatOnSave());
        final var editorFont = this.userPreferences.getEditorFont();
        addFontFamilies(List.of(editorFont.family(), EditorFont.DEFAULT.family()));
        this.selectedFontFamily.set(editorFont.family());
        this.selectedFontSize.set(Integer.valueOf(editorFont.size()));
        this.selectedTheme.set(this.userPreferences.getTheme());
        this.selectedLogLevel.set(this.userPreferences.getLogLevel());
    }

    /// {@return a read-only property for the available processor speeds}
    public ReadOnlyListProperty<ProcessorSpeed> processorSpeedsProperty() {
        return this.processorSpeeds.getReadOnlyProperty();
    }

    /// {@return the list of available processor speeds}
    public ObservableList<ProcessorSpeed> getProcessorSpeeds() {
        return this.processorSpeeds.get();
    }

    /// {@return a property for the selected processor speed}
    public ObjectProperty<ProcessorSpeed> selectedProcessorSpeedProperty() {
        return this.selectedProcessorSpeed;
    }

    /// {@return the currently selected processor speed}
    public ProcessorSpeed getSelectedProcessorSpeed() {
        return this.selectedProcessorSpeed.get();
    }

    /// {@return a read-only property for the available memory sizes}
    public ReadOnlyListProperty<MemorySize> memorySizesProperty() {
        return this.memorySizes.getReadOnlyProperty();
    }

    /// {@return the list of available memory sizes}
    public ObservableList<MemorySize> getMemorySizes() {
        return this.memorySizes.get();
    }

    /// {@return a property for the selected memory size}
    public ObjectProperty<MemorySize> selectedMemorySizeProperty() {
        return this.selectedMemorySize;
    }

    /// {@return the currently selected memory size}
    public MemorySize getSelectedMemorySize() {
        return this.selectedMemorySize.get();
    }

    /// {@return a read-only property for the available font families of the editor}
    public ReadOnlyListProperty<String> fontFamiliesProperty() {
        return this.fontFamilies.getReadOnlyProperty();
    }

    /// {@return the list of available font families of the editor}
    public ObservableList<String> getFontFamilies() {
        return this.fontFamilies.get();
    }

    /// Adds font families to the available ones.
    ///
    /// @param families the names of the font families
    void addFontFamilies(final List<String> families) {
        for (final var family : families) {
            final var index = Collections.binarySearch(this.modifiableFontFamilies, family,
                    String.CASE_INSENSITIVE_ORDER);
            if (index < 0) {
                this.modifiableFontFamilies.add(-index - 1, family);
            }
        }
    }

    /// {@return a property for the selected font family of the editor}
    public ObjectProperty<String> selectedFontFamilyProperty() {
        return this.selectedFontFamily;
    }

    /// {@return the currently selected font family of the editor}
    public String getSelectedFontFamily() {
        return this.selectedFontFamily.get();
    }

    /// {@return a read-only property for the available font sizes of the editor}
    public ReadOnlyListProperty<Integer> fontSizesProperty() {
        return this.fontSizes.getReadOnlyProperty();
    }

    /// {@return the list of available font sizes of the editor}
    public ObservableList<Integer> getFontSizes() {
        return this.fontSizes.get();
    }

    /// {@return a property for the selected font size of the editor}
    public ObjectProperty<Integer> selectedFontSizeProperty() {
        return this.selectedFontSize;
    }

    /// {@return the currently selected font size of the editor}
    public Integer getSelectedFontSize() {
        return this.selectedFontSize.get();
    }

    /// {@return a property for whether saving a source formats it}
    public BooleanProperty formatOnSaveProperty() {
        return this.formatOnSave;
    }

    /// {@return whether saving a source formats it}
    public boolean isFormatOnSave() {
        return this.formatOnSave.get();
    }

    /// {@return a read-only property for the available themes}
    public ReadOnlyListProperty<Theme> themesProperty() {
        return this.themes.getReadOnlyProperty();
    }

    /// {@return the list of available themes}
    public ObservableList<Theme> getThemes() {
        return this.themes.get();
    }

    /// {@return a property for the selected theme}
    public ObjectProperty<Theme> selectedThemeProperty() {
        return this.selectedTheme;
    }

    /// {@return the currently selected theme}
    public Theme getSelectedTheme() {
        return this.selectedTheme.get();
    }

    /// {@return a read-only property for the available log levels}
    public ReadOnlyListProperty<System.Logger.Level> logLevelsProperty() {
        return this.logLevels.getReadOnlyProperty();
    }

    /// {@return the list of available log levels}
    public ObservableList<System.Logger.Level> getLogLevels() {
        return this.logLevels.get();
    }

    /// {@return a property for the selected log level}
    public ObjectProperty<System.Logger.Level> selectedLogLevelProperty() {
        return this.selectedLogLevel;
    }

    /// {@return the currently selected log level}
    public System.Logger.Level getSelectedLogLevel() {
        return this.selectedLogLevel.get();
    }

    void restoreDefaults() {
        // Restore in this dialog only, user still needs to save the preferences
        this.selectedProcessorSpeed.set(UserPreferences.DEFAULT_PROCESSOR_SPEED);
        this.selectedMemorySize.set(UserPreferences.DEFAULT_MEMORY_SIZE);
        this.formatOnSave.set(false);
        this.selectedFontFamily.set(EditorFont.DEFAULT.family());
        this.selectedFontSize.set(Integer.valueOf(EditorFont.DEFAULT.size()));
        this.selectedTheme.set(UserPreferences.DEFAULT_THEME);
        this.selectedLogLevel.set(UserPreferences.DEFAULT_LOG_LEVEL);
    }

    void savePreferences() {
        this.userPreferences.putProcessorSpeed(getSelectedProcessorSpeed());
        this.userPreferences.putMemorySize(getSelectedMemorySize());
        this.userPreferences.putFormatOnSave(isFormatOnSave());
        this.userPreferences.putEditorFont(new EditorFont(getSelectedFontFamily(), getSelectedFontSize().intValue()));
        this.userPreferences.putTheme(getSelectedTheme());
        this.userPreferences.putLogLevel(getSelectedLogLevel());
    }
}
