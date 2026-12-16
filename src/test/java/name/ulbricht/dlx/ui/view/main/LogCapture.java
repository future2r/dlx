package name.ulbricht.dlx.ui.view.main;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/// Collects the log messages of one class while it is open.
final class LogCapture implements AutoCloseable {

    private final List<String> messages = new ArrayList<>();
    private final Logger logger;
    private final Level priorLevel;
    private final Handler handler = new Handler() {

        @Override
        public void publish(final LogRecord record) {
            LogCapture.this.messages.add(record.getLevel() + " " + record.getMessage());
        }

        @Override
        public void flush() {
            // Nothing is buffered
        }

        @Override
        public void close() {
            // Nothing to release
        }
    };

    LogCapture(final Class<?> source) {
        this.logger = Logger.getLogger(source.getName());
        this.priorLevel = this.logger.getLevel();
        this.logger.setLevel(Level.ALL);
        this.logger.addHandler(this.handler);
    }

    /// {@return the messages so far, each with its level in front}
    List<String> messages() {
        return List.copyOf(this.messages);
    }

    @Override
    public void close() {
        this.logger.removeHandler(this.handler);
        this.logger.setLevel(this.priorLevel);
    }
}
