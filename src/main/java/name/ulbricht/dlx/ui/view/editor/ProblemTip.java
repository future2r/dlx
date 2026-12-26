package name.ulbricht.dlx.ui.view.editor;

import static java.util.Objects.requireNonNull;

import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javafx.util.Duration;
import jfx.incubator.scene.control.richtext.CodeArea;
import jfx.incubator.scene.control.richtext.TextPos;

/// Shows the messages of the problems under the mouse as a tooltip of the code area.
final class ProblemTip {

    /// Finds the messages for a character.
    @FunctionalInterface
    interface Messages {

        /// {@return the messages, or an empty text if there is no problem}
        ///
        /// @param line   the index of the line
        /// @param column the index of the character
        String at(int line, int column);
    }

    private static final Duration DELAY = Duration.millis(300);
    private static final double MAX_WIDTH = 600;

    private final CodeArea area;
    private final Messages messages;
    private final Tooltip tooltip = new Tooltip();

    /// Creates the tooltip, which is installed only while there is something to show.
    ///
    /// @param area     the code area
    /// @param messages finds the messages
    ProblemTip(final CodeArea area, final Messages messages) {
        this.area = requireNonNull(area);
        this.messages = requireNonNull(messages);
        this.tooltip.setShowDelay(DELAY);
        this.tooltip.setShowDuration(Duration.INDEFINITE);
        this.tooltip.setWrapText(true);
        this.tooltip.setMaxWidth(MAX_WIDTH);
        area.addEventHandler(MouseEvent.MOUSE_MOVED, this::mouseMoved);
        area.addEventHandler(MouseEvent.MOUSE_EXITED, _ -> hide());
    }

    /// {@return the shown messages, or an empty text}
    String getText() {
        return this.tooltip.getText();
    }

    void hide() {
        show("");
    }

    private void mouseMoved(final MouseEvent event) {
        final var position = this.area.getTextPosition(event.getScreenX(), event.getScreenY());
        show(position == null || isBehindLine(position, event) ? ""
                : this.messages.at(position.index(), position.charIndex()));
    }

    /// {@return whether the mouse is right of the last character of the line} The position is the
    /// end of the line there, but also on the right half of the last character. One character
    /// further to the left, it is still the end of the line only in the first case.
    private boolean isBehindLine(final TextPos position, final MouseEvent event) {
        final var line = this.area.getPlainText(position.index());
        if (line.isEmpty() || position.offset() < line.length()) {
            return line.isEmpty();
        }
        final var last = line.charAt(line.length() - 1);
        final var character = new Text(last == '\t' ? " ".repeat(this.area.getTabSize()) : String.valueOf(last));
        character.setFont(this.area.getFont());
        final var left = this.area.getTextPosition(event.getScreenX() - character.getLayoutBounds().getWidth(),
                event.getScreenY());
        return left == null || left.index() != position.index() || left.offset() >= line.length();
    }

    private void show(final String text) {
        if (text.equals(this.tooltip.getText())) {
            return;
        }
        // Installed again, it appears at the new place of the mouse
        Tooltip.uninstall(this.area, this.tooltip);
        this.tooltip.setText(text);
        if (!text.isEmpty()) {
            Tooltip.install(this.area, this.tooltip);
        }
    }
}
