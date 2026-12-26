package name.ulbricht.dlx.config;

import static java.util.Objects.requireNonNull;

/// The font of the editor.
///
/// @param family the name of the font family, which may not be installed
/// @param size   the size in pixels, from [#MIN_SIZE] to [#MAX_SIZE]
public record EditorFont(String family, int size) {

    /// The smallest size.
    public static final int MIN_SIZE = 8;

    /// The largest size.
    public static final int MAX_SIZE = 40;

    /// The font without a choice of the user.
    public static final EditorFont DEFAULT = new EditorFont("Consolas", 14);

    /// Validates the record components.
    public EditorFont {
        requireNonNull(family);
        if (family.isBlank()) {
            throw new IllegalArgumentException("family must not be blank");
        }
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new IllegalArgumentException("invalid size: " + size);
        }
    }

    /// {@return the same font with another size, limited to the valid ones}
    ///
    /// @param newSize the size in pixels
    public EditorFont withSize(final int newSize) {
        return new EditorFont(this.family, Math.clamp(newSize, MIN_SIZE, MAX_SIZE));
    }
}
