package name.ulbricht.dlx.ui.view.preferences;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.config.InMemoryPreferencesFactory;
import name.ulbricht.dlx.config.MemorySize;
import name.ulbricht.dlx.config.ProcessorSpeed;
import name.ulbricht.dlx.config.UserPreferences;
import name.ulbricht.dlx.ui.scene.Theme;

@DisplayName("Preferences view model")
final class PreferencesViewModelTest {

    private static final List<Object> CHANGED = List.of(ProcessorSpeed.OFF, MemorySize.LARGE, Theme.DARK,
            System.Logger.Level.ERROR, true);
    private static final List<Object> DEFAULTS = List.of(UserPreferences.DEFAULT_PROCESSOR_SPEED,
            UserPreferences.DEFAULT_MEMORY_SIZE, UserPreferences.DEFAULT_THEME, UserPreferences.DEFAULT_LOG_LEVEL,
            false);

    private UserPreferences preferences;
    private PreferencesViewModel viewModel;

    @BeforeEach
    void setUp() {
        InMemoryPreferencesFactory.reset();
        this.preferences = new UserPreferences();
        this.viewModel = new PreferencesViewModel(this.preferences);
    }

    @Test
    @DisplayName("a changed selection is stored only when it is saved")
    void save() {
        selectChanged();
        assertEquals(DEFAULTS, stored());

        this.viewModel.savePreferences();

        assertEquals(CHANGED, stored());
        assertEquals(CHANGED, selected(new PreferencesViewModel(this.preferences)));
    }

    @Test
    @DisplayName("restoring the defaults changes the selection but not the stored values")
    void restoreDefaults() {
        selectChanged();
        this.viewModel.savePreferences();

        this.viewModel.restoreDefaults();

        assertEquals(DEFAULTS, selected(this.viewModel));
        assertEquals(CHANGED, stored());
    }

    private void selectChanged() {
        this.viewModel.selectedProcessorSpeedProperty().set(ProcessorSpeed.OFF);
        this.viewModel.selectedMemorySizeProperty().set(MemorySize.LARGE);
        this.viewModel.selectedThemeProperty().set(Theme.DARK);
        this.viewModel.selectedLogLevelProperty().set(System.Logger.Level.ERROR);
        this.viewModel.formatOnSaveProperty().set(true);
    }

    private List<Object> stored() {
        return List.of(this.preferences.getProcessorSpeed(), this.preferences.getMemorySize(),
                this.preferences.getTheme(), this.preferences.getLogLevel(), this.preferences.isFormatOnSave());
    }

    private static List<Object> selected(final PreferencesViewModel viewModel) {
        return List.of(viewModel.getSelectedProcessorSpeed(), viewModel.getSelectedMemorySize(),
                viewModel.getSelectedTheme(), viewModel.getSelectedLogLevel(), viewModel.isFormatOnSave());
    }
}
