package name.ulbricht.dlx.ui.view.main;

import javafx.scene.control.Tab;
import javafx.scene.control.Tooltip;
import name.ulbricht.dlx.ui.view.View;

/// Creates the tabs of the main view.
final class ViewTabs {

    /// Creates a tab that shows a view with its title and description.
    ///
    /// @param view the view, which becomes the user data of the tab
    /// @return the created tab
    static Tab create(final View<?, ?> view) {
        final var tab = new Tab();
        tab.setUserData(view);
        tab.setContent(view.getRoot());

        tab.textProperty().bind(view.titleProperty());

        final var tooltip = new Tooltip();
        tooltip.textProperty().bind(view.descriptionProperty());
        tab.setTooltip(tooltip);

        return tab;
    }

    private ViewTabs() {
        // Private constructor to prevent instantiation.
    }
}
