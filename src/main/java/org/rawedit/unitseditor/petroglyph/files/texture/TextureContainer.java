package org.rawedit.unitseditor.petroglyph.files.texture;

import java.util.Locale;

/**
 * The image file types. The type is detected by content: some {@code .dds} files of the games are in fact PNG or TGA
 * files, which the engine accepts.
 */
public enum TextureContainer {

    DDS("dds"),
    TGA("tga"),
    PNG("png"),
    JPG("jpg"),
    BMP("bmp");

    private final String extension;

    TextureContainer(String extension) {
        this.extension = extension;
    }

    public String extension() {
        return extension;
    }

    /**
     * Whether files of this type can be written with an alpha channel.
     */
    public boolean supportsAlpha() {
        return this == DDS || this == TGA || this == PNG;
    }

    /**
     * The type by the extension of a file name, null if it is none of them.
     */
    public static TextureContainer byName(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(".jpeg")) {
            return JPG;
        }
        for (TextureContainer container : values()) {
            if (name.endsWith("." + container.extension)) {
                return container;
            }
        }
        return null;
    }

    /**
     * The type by content. TGA has no signature, so it is the fallback if the header is plausible.
     *
     * @return null if the data is no image
     */
    public static TextureContainer detect(byte[] data) {
        if (startsWith(data, 'D', 'D', 'S', ' ')) {
            return DDS;
        }
        if (startsWith(data, 0x89, 'P', 'N', 'G')) {
            return PNG;
        }
        if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
            return JPG;
        }
        if (TgaCodec.isTga(data)) {
            return TGA;
        }
        if (startsWith(data, 'B', 'M')) {
            return BMP;
        }
        return null;
    }

    private static boolean startsWith(byte[] data, int... signature) {
        if (data.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((data[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
