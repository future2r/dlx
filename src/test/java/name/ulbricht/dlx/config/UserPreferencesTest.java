package name.ulbricht.dlx.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import name.ulbricht.dlx.ui.scene.Theme;

@DisplayName("User preferences")
final class UserPreferencesTest {

    private UserPreferences prefs;

    @BeforeEach
    void setUp() {
        InMemoryPreferencesFactory.reset();
        this.prefs = new UserPreferences();
    }

    @Test
    @DisplayName("the editor font is stored, and an invalid size is limited")
    void editorFont() {
        assertEquals(EditorFont.DEFAULT, this.prefs.getEditorFont());

        final var font = new EditorFont("Courier New", 20);
        this.prefs.putEditorFont(font);
        assertEquals(font, new UserPreferences().getEditorFont());

        Preferences.userRoot().node("name/ulbricht/dlx").putInt("editorFontSize", 1000);
        assertEquals(EditorFont.MAX_SIZE, this.prefs.getEditorFont().size());
    }

    @Test
    @DisplayName("getStageState returns default normal state when nothing saved")
    void stageStateDefaultByDefault() {
        final var result = this.prefs.getStageState("main");
        assertFalse(result.maximized());
        assertEquals(StageState.UNDEFINED, result.x());
        assertEquals(StageState.UNDEFINED, result.y());
        assertEquals(StageState.UNDEFINED, result.width());
        assertEquals(StageState.UNDEFINED, result.height());
    }

    @Test
    @DisplayName("putStageState then getStageState round-trips correctly")
    void stageStateRoundTrip() {
        final var expected = StageState.ofNormal(100, 200, 800, 600);
        this.prefs.putStageState("main", expected);

        final var restored = this.prefs.getStageState("main");
        assertEquals(expected, restored);
        assertFalse(restored.maximized());
    }

    @Test
    @DisplayName("putStageState with maximized stores only the maximized flag")
    void stageStateMaximized() {
        this.prefs.putStageState("main", StageState.ofMaximized());

        final var restored = this.prefs.getStageState("main");
        assertTrue(restored.maximized());
        assertEquals(StageState.UNDEFINED, restored.x());
        assertEquals(StageState.UNDEFINED, restored.y());
        assertEquals(StageState.UNDEFINED, restored.width());
        assertEquals(StageState.UNDEFINED, restored.height());
    }

    @Test
    @DisplayName("putStageState with null removes the saved values")
    void stageStateRemoval() {
        this.prefs.putStageState("main", StageState.ofNormal(10, 20, 640, 480));

        this.prefs.putStageState("main", null);

        final var restored = this.prefs.getStageState("main");
        assertFalse(restored.maximized());
        assertEquals(StageState.UNDEFINED, restored.x());
        assertEquals(StageState.UNDEFINED, restored.y());
        assertEquals(StageState.UNDEFINED, restored.width());
        assertEquals(StageState.UNDEFINED, restored.height());
    }

    @Test
    @DisplayName("Different stage IDs are independent")
    void stageStateIndependentIds() {
        final var stateA = StageState.ofNormal(0, 0, 500, 400);
        final var stateB = StageState.ofMaximized();

        this.prefs.putStageState("main", stateA);
        this.prefs.putStageState("other", stateB);

        final var restoredA = this.prefs.getStageState("main");
        final var restoredB = this.prefs.getStageState("other");

        assertEquals(stateA, restoredA);
        assertFalse(restoredA.maximized());

        assertTrue(restoredB.maximized());
    }

    @Test
    @DisplayName("A listener gets the new values of its preference only")
    void listener() {
        final var values = new ArrayList<Theme>();
        this.prefs.<Theme>addPreferenceChangeListener(UserPreferences.THEME_PROPERTY, values::add);

        this.prefs.putTheme(Theme.DARK);
        this.prefs.putMemorySize(MemorySize.LARGE);
        this.prefs.putTheme(Theme.LIGHT);

        assertEquals(List.of(Theme.DARK, Theme.LIGHT), values);
    }

    @Test
    @DisplayName("The stored values are available after a restart")
    void restart() {
        this.prefs.putTheme(Theme.DARK);
        this.prefs.addRecentFile(Path.of("first.s"));
        this.prefs.addRecentFile(Path.of("second.s"));
        assertTrue(this.prefs.getFolder().isEmpty());
        this.prefs.putFolder(Path.of("sources"));

        final var restarted = new UserPreferences();

        assertEquals(Path.of("sources"), restarted.getFolder().orElseThrow());
        this.prefs.putFolder(null);
        assertTrue(restarted.getFolder().isEmpty());

        assertEquals(Theme.DARK, restarted.getTheme());
        assertEquals(this.prefs.getRecentFiles(), restarted.getRecentFiles());
        assertEquals(2, restarted.getRecentFiles().size());
    }

    @Test
    @DisplayName("The last session replaces the one before completely")
    void session() {
        assertEquals(Session.EMPTY, this.prefs.getSession());
        final var first = Path.of("first.s");
        final var second = Path.of("second.s");
        final var session = new Session(List.of(first, second), second, first);

        this.prefs.putSession(session);
        assertEquals(session, new UserPreferences().getSession());

        this.prefs.putSession(new Session(List.of(first), null, null));
        assertEquals(new Session(List.of(first), null, null), this.prefs.getSession());
        // An entry left over from the larger list would come back here
        Preferences.userRoot().node("name/ulbricht/dlx/session").putInt("count", 2);
        assertEquals(List.of(first), this.prefs.getSession().files());
    }

    @Test
    @DisplayName("Invalid stored values are replaced by the defaults")
    void invalidValues() {
        final var node = Preferences.userRoot().node("name/ulbricht/dlx");
        node.put(UserPreferences.THEME_PROPERTY, "PINK");
        node.put(UserPreferences.RECENT_DIRECTORY_PROPERTY, "no such folder");
        // The entry 0 is missing
        node.node(UserPreferences.RECENT_FILES_PROPERTY).putInt("count", 2);
        node.node(UserPreferences.RECENT_FILES_PROPERTY).put("1", "valid.s");

        final var restarted = new UserPreferences();

        assertEquals(UserPreferences.DEFAULT_THEME, restarted.getTheme());
        assertEquals(Path.of(System.getProperty("user.home")), restarted.getRecentDirectory());
        assertEquals(List.of(Path.of("valid.s")), restarted.getRecentFiles());
    }

    @Nested
    @DisplayName("Recent Files")
    final class RecentFiles {

        @Test
        @DisplayName("recent files list is empty by default")
        void emptyByDefault() {
            assertTrue(UserPreferencesTest.this.prefs.getRecentFiles().isEmpty());
        }

        @Test
        @DisplayName("addRecentFile adds file to the list")
        void addRecentFile() {
            final var file = Path.of("/tmp/test.s");
            UserPreferencesTest.this.prefs.addRecentFile(file);

            assertEquals(List.of(file), UserPreferencesTest.this.prefs.getRecentFiles());
        }

        @Test
        @DisplayName("addRecentFile moves existing file to the front")
        void addRecentFileMovesToFront() {
            final var file1 = Path.of("/tmp/a.s");
            final var file2 = Path.of("/tmp/b.s");
            final var file3 = Path.of("/tmp/c.s");

            UserPreferencesTest.this.prefs.addRecentFile(file1);
            UserPreferencesTest.this.prefs.addRecentFile(file2);
            UserPreferencesTest.this.prefs.addRecentFile(file3);

            // Re-add file1 — should move to front
            UserPreferencesTest.this.prefs.addRecentFile(file1);

            assertEquals(List.of(file1, file3, file2), UserPreferencesTest.this.prefs.getRecentFiles());
        }

        @Test
        @DisplayName("addRecentFile limits list to five entries")
        void limitsToFive() {
            for (var i = 0; i < 7; i++) {
                UserPreferencesTest.this.prefs.addRecentFile(Path.of("/tmp/file" + i + ".s"));
            }

            assertEquals(5, UserPreferencesTest.this.prefs.getRecentFiles().size());
            assertEquals(Path.of("/tmp/file6.s"), UserPreferencesTest.this.prefs.getRecentFiles().getFirst());
            assertEquals(Path.of("/tmp/file2.s"), UserPreferencesTest.this.prefs.getRecentFiles().getLast());
        }

        @Test
        @DisplayName("removeRecentFile removes the file from the list")
        void removeRecentFile() {
            final var file1 = Path.of("/tmp/a.s");
            final var file2 = Path.of("/tmp/b.s");

            UserPreferencesTest.this.prefs.addRecentFile(file1);
            UserPreferencesTest.this.prefs.addRecentFile(file2);
            UserPreferencesTest.this.prefs.removeRecentFile(file1);

            assertEquals(List.of(file2), UserPreferencesTest.this.prefs.getRecentFiles());
        }

        @Test
        @DisplayName("clearRecentFiles empties the list")
        void clearRecentFiles() {
            UserPreferencesTest.this.prefs.addRecentFile(Path.of("/tmp/a.s"));
            UserPreferencesTest.this.prefs.addRecentFile(Path.of("/tmp/b.s"));
            UserPreferencesTest.this.prefs.clearRecentFiles();

            assertTrue(UserPreferencesTest.this.prefs.getRecentFiles().isEmpty());
        }
    }
}
