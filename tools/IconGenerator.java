import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import javax.imageio.ImageIO;

/// Draws the application icon: a processor chip seen from above, a dark grey package with five
/// pins on every side, a transparent gap and an orange die in the middle.
///
/// Run from the project root with `java tools/IconGenerator.java`. Every size is drawn on its own
/// with Java2D; sizes below 48 px are snapped to whole pixels, and the smallest ones get three pins
/// per side instead of five.
public final class IconGenerator {

    private static final Path WINDOW_ICONS = Path.of("src/main/resources/name/ulbricht/dlx/icons");
    private static final Path WINDOWS_ICON = Path.of("src/packaging/windows/dlx.ico");
    private static final Path LINUX_ICON = Path.of("src/packaging/linux/dlx.png");
    private static final Path MACOS_ICON = Path.of("src/packaging/macos/dlx.icns");

    private static final int[] WINDOW_SIZES = {16, 20, 24, 32, 40, 48, 64, 128, 256};
    private static final int[] ICO_SIZES = {16, 20, 24, 32, 40, 48, 64, 256};
    private static final int[] ICNS_SIZES = {16, 32, 64, 128, 256, 512, 1024};
    private static final String[] ICNS_TYPES = {"icp4", "icp5", "icp6", "ic07", "ic08", "ic09", "ic10"};
    private static final int LINUX_SIZE = 256;

    private static final Color PACKAGE = new Color(0x404040);
    private static final Color DIE = new Color(0xFF6A00);

    // Geometry of the original 256 px design, in pixels of that design
    private static final double BODY_INSET = 29.25;
    private static final double BODY_CORNER = 39;
    private static final double BODY_WIDTH = 31.5;
    private static final double GAP_WIDTH = 13.5;
    private static final double HOLE_CORNER = 12;
    private static final double DIE_CORNER = 6;
    private static final double PIN_WIDTH = 15;
    private static final double PIN_SPAN = 135;
    private static final double PIN_CORNER = 6;
    private static final double DESIGN_SIZE = 256;

    private IconGenerator() {
    }

    /// Writes all icon files; existing files are overwritten.
    ///
    /// @param args not used
    /// @throws IOException if a file cannot be written
    public static void main(final String[] args) throws IOException {
        for (final var size : WINDOW_SIZES) {
            writePng(WINDOW_ICONS.resolve("app-" + size + ".png"), size);
        }
        writeIco(WINDOWS_ICON, ICO_SIZES);
        writePng(LINUX_ICON, LINUX_SIZE);
        writeIcns(MACOS_ICON);
    }

    /// The motif. The package (with its pins) is one area with the gap cut out, so that the gap
    /// stays transparent; the die is filled on top.
    private static void draw(final Graphics2D g, final int size) {
        final var unit = size / DESIGN_SIZE;
        final var snap = size < 48;
        final var pins = size < 32 ? 3 : 5;

        // Insets of the package, the gap and the die; whole pixels for small sizes
        final var body = snap ? Math.round(BODY_INSET * unit) : BODY_INSET * unit;
        final var hole = body + (snap ? Math.max(1, Math.round(BODY_WIDTH * unit)) : BODY_WIDTH * unit);
        final var die = hole + (snap ? Math.max(1, Math.round(GAP_WIDTH * unit)) : GAP_WIDTH * unit);

        // Pins of equal width and spacing, centred on each side; even pixel sizes keep them centred
        final double pinWidth;
        final double pinGap;
        if (snap) {
            pinWidth = Math.max(2, 2 * Math.round(PIN_WIDTH * unit * 5 / pins / 2));
            pinGap = Math.max(1, Math.round((PIN_SPAN * unit - pins * pinWidth) / (pins - 1)));
        } else {
            pinWidth = PIN_WIDTH * unit;
            pinGap = (PIN_SPAN * unit - pins * pinWidth) / (pins - 1);
        }
        final var pinStart = (size - (pins * pinWidth + (pins - 1) * pinGap)) / 2;
        final var pinLength = body + (hole - body) / 2;
        final var pinCorner = snap ? 0 : PIN_CORNER * unit;

        final var chip = new Area(new RoundRectangle2D.Double(body, body, size - 2 * body, size - 2 * body,
                BODY_CORNER * unit, BODY_CORNER * unit));
        for (var i = 0; i < pins; i++) {
            final var position = pinStart + i * (pinWidth + pinGap);
            chip.add(pin(position, 0, pinWidth, pinLength, pinCorner));
            chip.add(pin(position, size - pinLength, pinWidth, pinLength, pinCorner));
            chip.add(pin(0, position, pinLength, pinWidth, pinCorner));
            chip.add(pin(size - pinLength, position, pinLength, pinWidth, pinCorner));
        }
        chip.subtract(new Area(square(size, hole, snap ? 0 : HOLE_CORNER * unit)));
        g.setColor(PACKAGE);
        g.fill(chip);

        g.setColor(DIE);
        g.fill(square(size, die, snap ? 0 : DIE_CORNER * unit));
    }

    /// A pin, rounded at its outer end only when `corner` is positive.
    private static Area pin(final double x, final double y, final double width, final double height,
            final double corner) {
        if (corner <= 0) {
            return new Area(new Rectangle2D.Double(x, y, width, height));
        }
        return new Area(new RoundRectangle2D.Double(x, y, width, height, corner, corner));
    }

    /// A centred square with the given inset from the border of the image.
    private static RoundRectangle2D square(final int size, final double inset, final double corner) {
        return new RoundRectangle2D.Double(inset, inset, size - 2 * inset, size - 2 * inset, corner, corner);
    }

    private static byte[] render(final int size) throws IOException {
        final var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final var g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        draw(g, size);
        g.dispose();
        final var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    private static void writePng(final Path file, final int size) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, render(size));
    }

    /// Writes a Windows icon whose entries are PNG images (supported since Windows Vista).
    private static void writeIco(final Path file, final int... sizes) throws IOException {
        final var pngs = new ArrayList<byte[]>();
        for (final var size : sizes) {
            pngs.add(render(size));
        }
        final var headerSize = 6 + 16 * sizes.length;
        final var total = headerSize + pngs.stream().mapToInt(png -> png.length).sum();
        final var buffer = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        var offset = headerSize;
        for (var i = 0; i < sizes.length; i++) {
            final var dimension = (byte) (sizes[i] >= 256 ? 0 : sizes[i]);
            buffer.put(dimension).put(dimension).put((byte) 0).put((byte) 0);
            buffer.putShort((short) 1).putShort((short) 32);
            buffer.putInt(pngs.get(i).length).putInt(offset);
            offset += pngs.get(i).length;
        }
        pngs.forEach(buffer::put);
        Files.createDirectories(file.getParent());
        Files.write(file, buffer.array());
    }

    /// Writes a macOS icon whose entries are PNG images.
    private static void writeIcns(final Path file) throws IOException {
        final var entries = new ByteArrayOutputStream();
        for (var i = 0; i < ICNS_SIZES.length; i++) {
            final var png = render(ICNS_SIZES[i]);
            entries.write(ICNS_TYPES[i].getBytes(StandardCharsets.US_ASCII));
            entries.write(ByteBuffer.allocate(4).putInt(8 + png.length).array());
            entries.write(png);
        }
        final var icns = new ByteArrayOutputStream();
        icns.write("icns".getBytes(StandardCharsets.US_ASCII));
        icns.write(ByteBuffer.allocate(4).putInt(8 + entries.size()).array());
        entries.writeTo(icns);
        Files.createDirectories(file.getParent());
        Files.write(file, icns.toByteArray());
    }
}
