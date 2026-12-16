package name.ulbricht.dlx.service;

import java.util.ArrayList;
import java.util.List;

/// Thread-safe console output buffer that notifies listeners about changes.
///
/// Used by [TrapHandler] to receive program output from trap instructions and by
/// the Console view to display it. The listener callbacks are invoked on the
/// calling thread (typically the simulation thread).
public final class Console {

    /// The maximum length of the output. When it is exceeded, the oldest output is removed.
    public static final int MAX_LENGTH = 100_000;

    /// The length that is kept then. It is shorter than the maximum, so that not every
    /// further output removes something.
    private static final int KEPT_LENGTH = 90_000;

    private final StringBuilder buffer = new StringBuilder();

    private final List<ConsoleListener> listeners = new ArrayList<>();

    /// Creates a new console service instance.
    public Console() {
    }

    /// Appends text to the console output and notifies listeners.
    ///
    /// @param text the text to append; must not be `null`
    public void append(final String text) {
        synchronized (this.buffer) {
            this.buffer.append(text);
            if (this.buffer.length() > MAX_LENGTH) {
                this.buffer.delete(0, this.buffer.length() - KEPT_LENGTH);
            }
        }
        notifyListeners();
    }

    /// Clears all console output and notifies listeners.
    public void clear() {
        synchronized (this.buffer) {
            if (this.buffer.isEmpty()) {
                return;
            }
            this.buffer.setLength(0);
        }
        notifyListeners();
    }

    /// {@return the current console text}
    public String snapshot() {
        synchronized (this.buffer) {
            return this.buffer.toString();
        }
    }

    /// Registers a listener for console changes.
    ///
    /// @param listener the listener to add
    public synchronized void addListener(final ConsoleListener listener) {
        this.listeners.add(listener);
    }

    /// Unregisters a previously registered listener.
    ///
    /// @param listener the listener to remove
    public synchronized void removeListener(final ConsoleListener listener) {
        this.listeners.remove(listener);
    }

    private void notifyListeners() {
        final List<ConsoleListener> currentListeners;
        synchronized (this) {
            if (this.listeners.isEmpty()) {
                return;
            }
            currentListeners = List.copyOf(this.listeners);
        }
        currentListeners.forEach(ConsoleListener::consoleChanged);
    }

    /// Listener for changes of the console output.
    @FunctionalInterface
    public interface ConsoleListener {

        /// Called when console output was appended or cleared.
        void consoleChanged();
    }
}
