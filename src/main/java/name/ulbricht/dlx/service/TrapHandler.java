package name.ulbricht.dlx.service;

import static java.util.Objects.requireNonNull;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import name.ulbricht.dlx.simulator.ReadOnlyMemory;
import name.ulbricht.dlx.simulator.TrapListener;

/// Bridges non-halt trap instructions to the [Console] service.
///
/// Supported trap numbers:
///
/// - **1** - Print integer: writes the signed decimal value of R4.
/// - **2** - Print character: writes the character whose Unicode code point is in
///   R4. Of any other value only the lower 16 bits are used.
/// - **3** - Print string: writes a null-terminated UTF-8 string starting at
///   the memory address in R4.
///
/// Unknown trap numbers are silently ignored.
public final class TrapHandler implements TrapListener {

    private static final int TRAP_PRINT_INT = 1;
    private static final int TRAP_PRINT_CHAR = 2;
    private static final int TRAP_PRINT_STRING = 3;

    private final Console console;
    private boolean stopped;

    /// Creates a handler that writes trap output to the given console.
    ///
    /// @param console the console to write to; must not be `null`
    public TrapHandler(final Console console) {
        this.console = requireNonNull(console, "console must not be null");
    }

    @Override
    public void trapRetired(final TrapEvent event) {
        final var r4 = event.registers().read(4);
        switch (event.trapNumber()) {
            case TRAP_PRINT_INT -> print(Integer.toString(r4));
            case TRAP_PRINT_CHAR -> print(toCharacter(r4));
            case TRAP_PRINT_STRING -> print(readString(event.memory(), r4));
            default -> { /* unknown trap — ignored */ }
        }
    }

    /// Stops the output. Nothing is written after this method has returned, even if a
    /// trap is being handled by another thread.
    public synchronized void stop() {
        this.stopped = true;
    }

    private synchronized void print(final String text) {
        if (!this.stopped) {
            this.console.append(text);
        }
    }

    private static String toCharacter(final int value) {
        return Character.toString(Character.isValidCodePoint(value) ? value : value & 0xFFFF);
    }

    private static String readString(final ReadOnlyMemory memory, final int startAddr) {
        final var bytes = new ByteArrayOutputStream();
        var addr = startAddr;
        var b = memory.loadByteU(addr);
        while (b != 0) {
            bytes.write(b);
            addr++;
            b = memory.loadByteU(addr);
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }
}
