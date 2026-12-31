package org.rawedit.unitseditor.petroglyph.files.texture;

/**
 * The formats in which a texture can be stored.
 */
public enum TextureFormat {

    DXT1("DXT1 (BC1)", 4, true, false),
    DXT3("DXT3 (BC2)", 8, true, true),
    DXT5("DXT5 (BC3)", 8, true, true),
    ARGB8("A8R8G8B8", 32, false, true),
    RGB8("R8G8B8", 24, false, false),
    /** Formats that are only read, e.g. 16-bit or luminance. */
    OTHER("", 0, false, true);

    private final String displayName;
    private final int bitsPerPixel;
    private final boolean compressed;
    private final boolean alpha;

    TextureFormat(String displayName, int bitsPerPixel, boolean compressed, boolean alpha) {
        this.displayName = displayName;
        this.bitsPerPixel = bitsPerPixel;
        this.compressed = compressed;
        this.alpha = alpha;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * Bits per pixel, 0 for {@link #OTHER}.
     */
    public int bitsPerPixel() {
        return bitsPerPixel;
    }

    public boolean isCompressed() {
        return compressed;
    }

    /**
     * Whether the format stores more than one bit of alpha.
     */
    public boolean hasAlpha() {
        return alpha;
    }
}
