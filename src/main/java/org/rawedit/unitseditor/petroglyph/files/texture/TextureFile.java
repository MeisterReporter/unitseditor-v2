package org.rawedit.unitseditor.petroglyph.files.texture;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * A decoded texture file.
 *
 * @param container  the file type found in the content (not by extension)
 * @param format     the pixel format
 * @param formatName the exact name of the format, also for {@link TextureFormat#OTHER}
 * @param surfaces   the cube faces or volume slices (one for normal textures), each with its mip levels
 * @param cube       whether the surfaces are cube faces
 * @param volume     whether the surfaces are slices of a volume texture
 * @param rle        TGA: run length encoded
 * @param topDown    TGA: top row stored first
 */
public record TextureFile(TextureContainer container, TextureFormat format, String formatName,
                          List<List<TextureImage>> surfaces, boolean cube, boolean volume, boolean rle,
                          boolean topDown) {

    /**
     * Reads any supported image file; the type is detected by content.
     *
     * @throws IOException if the data is no image or damaged
     */
    public static TextureFile read(byte[] data) throws IOException {
        TextureContainer container = TextureContainer.detect(data);
        if (container == null) {
            throw new IOException("Unknown image format");
        }
        return switch (container) {
            case DDS -> DdsCodec.read(data);
            case TGA -> {
                TgaCodec.Decoded tga = TgaCodec.read(data);
                yield single(container, tga.image(), tga.bits() == 32, tga.bits() + " bit", tga.rle(), tga.topDown());
            }
            default -> {
                BufferedImage image = ImageIO.read(new ByteArrayInputStream(data));
                if (image == null) {
                    throw new IOException("Unsupported variant of a %s image".formatted(container));
                }
                yield single(container, TextureImage.of(image), image.getColorModel().hasAlpha(),
                        image.getColorModel().getPixelSize() + " bit", false, false);
            }
        };
    }

    public static TextureFile read(InputStream in) throws IOException {
        return read(in.readAllBytes());
    }

    private static TextureFile single(TextureContainer container, TextureImage image, boolean alpha, String name,
                                      boolean rle, boolean topDown) {
        return new TextureFile(container, alpha ? TextureFormat.ARGB8 : TextureFormat.RGB8, name,
                List.of(List.of(image)), false, false, rle, topDown);
    }

    /**
     * The largest level of the first surface.
     */
    public TextureImage image() {
        return surfaces.getFirst().getFirst();
    }

    public int width() {
        return image().width();
    }

    public int height() {
        return image().height();
    }

    public int mipCount() {
        return surfaces.getFirst().size();
    }

    /**
     * Whether the texture can be written again: cube maps and volume textures are only shown.
     */
    public boolean isEditable() {
        return !cube && !volume;
    }

    /**
     * How an image is written.
     *
     * @param container type of the file
     * @param format    pixel format; for TGA, PNG and BMP it decides about the alpha channel
     * @param mipMaps   DDS only: generate mip maps
     * @param rle       TGA only: run length encoding
     * @param topDown   TGA only: top row first
     */
    public record WriteOptions(TextureContainer container, TextureFormat format, boolean mipMaps, boolean rle,
                               boolean topDown) {

        public WriteOptions(TextureContainer container, TextureFormat format, boolean mipMaps) {
            this(container, format, mipMaps, container == TextureContainer.TGA, false);
        }

        /**
         * The options that keep the properties of a file. A format that cannot be written becomes A8R8G8B8.
         */
        public static WriteOptions of(TextureFile file) {
            return new WriteOptions(
                    file.container,
                    file.format == TextureFormat.OTHER ? TextureFormat.ARGB8 : file.format,
                    file.container == TextureContainer.DDS && file.mipCount() > 1,
                    file.rle,
                    file.topDown
            );
        }

        public WriteOptions withFormat(TextureFormat format) {
            return new WriteOptions(container, format, mipMaps, rle, topDown);
        }

        public WriteOptions withMipMaps(boolean mipMaps) {
            return new WriteOptions(container, format, mipMaps, rle, topDown);
        }
    }

    /**
     * Encodes an image as file content.
     */
    public static byte[] write(TextureImage image, WriteOptions options) throws IOException {
        boolean alpha = options.format().hasAlpha() && options.container().supportsAlpha();
        return switch (options.container()) {
            case DDS -> DdsCodec.write(image, options.format(), options.mipMaps());
            case TGA -> TgaCodec.write(image, alpha, options.rle(), options.topDown());
            case JPG -> writeJpg(image);
            case PNG, BMP -> {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (!ImageIO.write(image.toBufferedImage(alpha), options.container().extension(), out)) {
                    throw new IOException("No writer for " + options.container());
                }
                yield out.toByteArray();
            }
        };
    }

    private static byte[] writeJpg(TextureImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(stream);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(0.95f);
            writer.write(null, new IIOImage(image.toBufferedImage(false), null, null), parameters);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }
}
