package org.rawedit.unitseditor.petroglyph.files.texture;

import java.util.stream.IntStream;

/**
 * Decodes and encodes the S3TC block formats DXT1, DXT3 and DXT5.
 */
public final class BlockCompression {

    private BlockCompression() {
    }

    /**
     * Size in bytes of a compressed image; blocks at the edge are padded.
     */
    public static int size(TextureFormat format, int width, int height) {
        return Math.max((width + 3) / 4, 1) * Math.max((height + 3) / 4, 1) * (format == TextureFormat.DXT1 ? 8 : 16);
    }

    // -------------
    // Decoding   --
    // -------------

    /**
     * Decodes an image to straight ARGB.
     */
    public static int[] decode(TextureFormat format, byte[] data, int offset, int width, int height) {
        int[] pixels = new int[width * height];
        int blockSize = format == TextureFormat.DXT1 ? 8 : 16;
        int columns = (width + 3) / 4;
        IntStream.range(0, (height + 3) / 4).parallel().forEach(blockY -> {
            int[] block = new int[16];
            int[] colors = new int[4];
            int[] alphas = new int[8];
            for (int blockX = 0; blockX < columns; blockX++) {
                int position = offset + (blockY * columns + blockX) * blockSize;
                decodeColors(data, position + blockSize - 8, format == TextureFormat.DXT1, block, colors);
                if (format == TextureFormat.DXT3) {
                    long bits = readLong(data, position);
                    for (int i = 0; i < 16; i++) {
                        block[i] = block[i] & 0xFFFFFF | (int) (bits >>> i * 4 & 15) * 17 << 24;
                    }
                } else if (format == TextureFormat.DXT5) {
                    decodeAlpha(data, position, block, alphas);
                }
                int right = Math.min(4, width - blockX * 4);
                int bottom = Math.min(4, height - blockY * 4);
                for (int y = 0; y < bottom; y++) {
                    System.arraycopy(block, y * 4, pixels, (blockY * 4 + y) * width + blockX * 4, right);
                }
            }
        });
        return pixels;
    }

    private static long readLong(byte[] data, int position) {
        long value = 0;
        for (int i = 7; i >= 0; i--) {
            value = value << 8 | data[position + i] & 0xFF;
        }
        return value;
    }

    private static int expand565(int color) {
        int r = color >> 11 & 31;
        int g = color >> 5 & 63;
        int b = color & 31;
        return (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | (b << 3 | b >> 2);
    }

    private static int mix(int first, int second, int firstWeight, int secondWeight) {
        int sum = firstWeight + secondWeight;
        int r = ((first >> 16 & 0xFF) * firstWeight + (second >> 16 & 0xFF) * secondWeight) / sum;
        int g = ((first >> 8 & 0xFF) * firstWeight + (second >> 8 & 0xFF) * secondWeight) / sum;
        int b = ((first & 0xFF) * firstWeight + (second & 0xFF) * secondWeight) / sum;
        return r << 16 | g << 8 | b;
    }

    /**
     * The four colours of a block. Only DXT1 has the mode with three colours and transparency.
     */
    private static void palette(int color0, int color1, boolean threeColorMode, int[] colors) {
        int first = expand565(color0);
        int second = expand565(color1);
        colors[0] = 0xFF000000 | first;
        colors[1] = 0xFF000000 | second;
        if (color0 > color1 || !threeColorMode) {
            colors[2] = 0xFF000000 | mix(first, second, 2, 1);
            colors[3] = 0xFF000000 | mix(first, second, 1, 2);
        } else {
            colors[2] = 0xFF000000 | mix(first, second, 1, 1);
            colors[3] = 0;
        }
    }

    private static void decodeColors(byte[] data, int position, boolean dxt1, int[] block, int[] colors) {
        int color0 = data[position] & 0xFF | (data[position + 1] & 0xFF) << 8;
        int color1 = data[position + 2] & 0xFF | (data[position + 3] & 0xFF) << 8;
        palette(color0, color1, dxt1, colors);
        for (int y = 0; y < 4; y++) {
            int bits = data[position + 4 + y];
            for (int x = 0; x < 4; x++) {
                block[y * 4 + x] = colors[bits >> x * 2 & 3];
            }
        }
    }

    private static void alphaPalette(int alpha0, int alpha1, int[] alphas) {
        alphas[0] = alpha0;
        alphas[1] = alpha1;
        if (alpha0 > alpha1) {
            for (int i = 1; i < 7; i++) {
                alphas[i + 1] = ((7 - i) * alpha0 + i * alpha1) / 7;
            }
        } else {
            for (int i = 1; i < 5; i++) {
                alphas[i + 1] = ((5 - i) * alpha0 + i * alpha1) / 5;
            }
            alphas[6] = 0;
            alphas[7] = 255;
        }
    }

    private static void decodeAlpha(byte[] data, int position, int[] block, int[] alphas) {
        alphaPalette(data[position] & 0xFF, data[position + 1] & 0xFF, alphas);
        long bits = readLong(data, position) >>> 16;
        for (int i = 0; i < 16; i++) {
            block[i] = block[i] & 0xFFFFFF | alphas[(int) (bits >>> i * 3 & 7)] << 24;
        }
    }

    // -------------
    // Encoding   --
    // -------------

    /**
     * Encodes an image. DXT1 stores pixels with less than half opacity as transparent.
     */
    public static byte[] encode(TextureFormat format, TextureImage image) {
        int width = image.width();
        int height = image.height();
        int blockSize = format == TextureFormat.DXT1 ? 8 : 16;
        int columns = (width + 3) / 4;
        byte[] data = new byte[size(format, width, height)];
        IntStream.range(0, (height + 3) / 4).parallel().forEach(blockY -> {
            BlockEncoder encoder = new BlockEncoder();
            for (int blockX = 0; blockX < columns; blockX++) {
                // Blocks at the edge repeat the last pixels
                for (int y = 0; y < 4; y++) {
                    int row = Math.min(blockY * 4 + y, height - 1) * width;
                    for (int x = 0; x < 4; x++) {
                        encoder.block[y * 4 + x] = image.pixels()[row + Math.min(blockX * 4 + x, width - 1)];
                    }
                }
                encoder.encode(format, data, (blockY * columns + blockX) * blockSize);
            }
        });
        return data;
    }

    /**
     * Encodes single blocks: end points from the principal axis of the colours, then a least squares fit repeated while
     * it reduces the error.
     */
    private static final class BlockEncoder {

        private static final int REFINEMENTS = 8;
        /** Weight of the squared error per channel, close to the sensitivity of the eye. */
        private static final int RED = 3;
        private static final int GREEN = 6;
        private static final int BLUE = 1;

        private final int[] block = new int[16];
        private final int[] colors = new int[4];
        private final int[] alphas = new int[8];
        private final int[] indices = new int[16];
        private final int[] bestIndices = new int[16];
        private int bestColor0;
        private int bestColor1;
        private long bestError;
        /** Whether the current block uses the mode with three colours and transparency. */
        private boolean threeColors;

        void encode(TextureFormat format, byte[] out, int position) {
            boolean transparent = false;
            if (format == TextureFormat.DXT1) {
                for (int pixel : block) {
                    transparent |= pixel >>> 24 < 128;
                }
            } else if (format == TextureFormat.DXT3) {
                for (int i = 0; i < 16; i += 2) {
                    int low = ((block[i] >>> 24) * 15 + 127) / 255;
                    int high = ((block[i + 1] >>> 24) * 15 + 127) / 255;
                    out[position + i / 2] = (byte) (low | high << 4);
                }
                position += 8;
            } else {
                encodeAlpha(out, position);
                position += 8;
            }
            encodeColors(transparent, out, position);
        }

        // ------------
        // Colours   --
        // ------------

        private void encodeColors(boolean transparent, byte[] out, int position) {
            threeColors = transparent;
            bestError = Long.MAX_VALUE;
            double[] mean = new double[3];
            int count = 0;
            for (int pixel : block) {
                if (transparent && pixel >>> 24 < 128) continue;
                mean[0] += pixel >> 16 & 0xFF;
                mean[1] += pixel >> 8 & 0xFF;
                mean[2] += pixel & 0xFF;
                count++;
            }
            if (count == 0) {
                // Everything transparent: colour 0 <= colour 1 and only index 3
                writeColors(0, 0, null, out, position);
                return;
            }
            boolean uniform = true;
            int reference = -1;
            for (int pixel : block) {
                if (transparent && pixel >>> 24 < 128) continue;
                if (reference == -1) {
                    reference = pixel & 0xFFFFFF;
                }
                uniform &= (pixel & 0xFFFFFF) == reference;
            }
            for (int i = 0; i < 3; i++) {
                mean[i] /= count;
            }
            if (uniform) {
                tryUniform(reference, transparent);
            } else {
                double[] axis = principalAxis(mean, transparent);
                double minimum = Double.MAX_VALUE;
                double maximum = -Double.MAX_VALUE;
                for (int pixel : block) {
                    if (transparent && pixel >>> 24 < 128) continue;
                    double distance = ((pixel >> 16 & 0xFF) - mean[0]) * axis[0]
                            + ((pixel >> 8 & 0xFF) - mean[1]) * axis[1] + ((pixel & 0xFF) - mean[2]) * axis[2];
                    minimum = Math.min(minimum, distance);
                    maximum = Math.max(maximum, distance);
                }
                int first = to565(mean[0] + axis[0] * maximum, mean[1] + axis[1] * maximum, mean[2] + axis[2] * maximum);
                int second = to565(mean[0] + axis[0] * minimum, mean[1] + axis[1] * minimum, mean[2] + axis[2] * minimum);
                refine(first, second, transparent);
                // The outer colours moved inwards often fit blocks with few outliers better
                double inset = (maximum - minimum) / 16;
                refine(to565(mean[0] + axis[0] * (maximum - inset), mean[1] + axis[1] * (maximum - inset),
                                mean[2] + axis[2] * (maximum - inset)),
                        to565(mean[0] + axis[0] * (minimum + inset), mean[1] + axis[1] * (minimum + inset),
                                mean[2] + axis[2] * (minimum + inset)), transparent);
                searchNeighbours(transparent);
            }
            writeColors(bestColor0, bestColor1, bestIndices, out, position);
        }

        /**
         * The end points whose mixture in index 2 is closest to a single colour, per channel.
         */
        private void tryUniform(int color, boolean transparent) {
            int[] sizes = {31, 63, 31};
            int[] best0 = new int[3];
            int[] best1 = new int[3];
            for (int channel = 0; channel < 3; channel++) {
                int wanted = color >> (16 - channel * 8) & 0xFF;
                int bits = sizes[channel] == 63 ? 6 : 5;
                int bestDistance = Integer.MAX_VALUE;
                for (int a = 0; a <= sizes[channel]; a++) {
                    int first = bits == 6 ? a << 2 | a >> 4 : a << 3 | a >> 2;
                    for (int b = Math.max(0, a - 3); b <= Math.min(sizes[channel], a + 3); b++) {
                        int second = bits == 6 ? b << 2 | b >> 4 : b << 3 | b >> 2;
                        int value = transparent ? (first + second) / 2 : (2 * first + second) / 3;
                        // Prefer end points close together, decoders round the mixture differently
                        int distance = Math.abs(value - wanted) * 16 + Math.abs(a - b);
                        if (distance < bestDistance) {
                            bestDistance = distance;
                            best0[channel] = a;
                            best1[channel] = b;
                        }
                    }
                }
            }
            tryEndPoints(best0[0] << 11 | best0[1] << 5 | best0[2], best1[0] << 11 | best1[1] << 5 | best1[2],
                    transparent);
        }

        private double[] principalAxis(double[] mean, boolean transparent) {
            double rr = 0, rg = 0, rb = 0, gg = 0, gb = 0, bb = 0;
            for (int pixel : block) {
                if (transparent && pixel >>> 24 < 128) continue;
                double r = (pixel >> 16 & 0xFF) - mean[0];
                double g = (pixel >> 8 & 0xFF) - mean[1];
                double b = (pixel & 0xFF) - mean[2];
                rr += r * r;
                rg += r * g;
                rb += r * b;
                gg += g * g;
                gb += g * b;
                bb += b * b;
            }
            // Power iteration, starting with the row of the largest variance
            double x = rr, y = rg, z = rb;
            if (gg > rr && gg >= bb) {
                x = rg;
                y = gg;
                z = gb;
            } else if (bb > rr) {
                x = rb;
                y = gb;
                z = bb;
            }
            for (int i = 0; i < 8; i++) {
                double nx = rr * x + rg * y + rb * z;
                double ny = rg * x + gg * y + gb * z;
                double nz = rb * x + gb * y + bb * z;
                double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (length < 1e-9) break;
                x = nx / length;
                y = ny / length;
                z = nz / length;
            }
            double length = Math.sqrt(x * x + y * y + z * z);
            return new double[]{x / length, y / length, z / length};
        }

        /**
         * Repeats: assign the pixels to the palette, then compute the best end points for this assignment.
         */
        private void refine(int first, int second, boolean transparent) {
            for (int i = 0; i < REFINEMENTS; i++) {
                if (!tryEndPoints(first, second, transparent)) {
                    return;
                }
                double aa = 0, ab = 0, bb = 0;
                double[] ax = new double[3];
                double[] bx = new double[3];
                for (int k = 0; k < 16; k++) {
                    if (transparent && block[k] >>> 24 < 128) continue;
                    double a = switch (bestIndices[k]) {
                        case 0 -> 1;
                        case 1 -> 0;
                        case 2 -> transparent ? 0.5 : 2.0 / 3;
                        default -> 1.0 / 3;
                    };
                    double b = 1 - a;
                    aa += a * a;
                    ab += a * b;
                    bb += b * b;
                    for (int channel = 0; channel < 3; channel++) {
                        int value = block[k] >> (16 - channel * 8) & 0xFF;
                        ax[channel] += a * value;
                        bx[channel] += b * value;
                    }
                }
                double determinant = aa * bb - ab * ab;
                if (Math.abs(determinant) < 1e-9) {
                    return;
                }
                first = to565((ax[0] * bb - bx[0] * ab) / determinant, (ax[1] * bb - bx[1] * ab) / determinant,
                        (ax[2] * bb - bx[2] * ab) / determinant);
                second = to565((bx[0] * aa - ax[0] * ab) / determinant, (bx[1] * aa - ax[1] * ab) / determinant,
                        (bx[2] * aa - ax[2] * ab) / determinant);
            }
        }

        /**
         * Tests end points one step apart per channel, which corrects the rounding to 5 and 6 bits.
         */
        private void searchNeighbours(boolean transparent) {
            int[] steps = {1 << 11, 1 << 5, 1};
            int[] masks = {31 << 11, 63 << 5, 31};
            for (int pass = 0; pass < 2; pass++) {
                boolean improved = false;
                for (int channel = 0; channel < 3; channel++) {
                    for (int end = 0; end < 2; end++) {
                        for (int direction = -1; direction <= 1; direction += 2) {
                            int color = end == 0 ? bestColor0 : bestColor1;
                            int value = (color & masks[channel]) + direction * steps[channel];
                            if (value < 0 || value > masks[channel]) continue;
                            int changed = color & ~masks[channel] | value;
                            improved |= end == 0 ? tryEndPoints(changed, bestColor1, transparent)
                                    : tryEndPoints(bestColor0, changed, transparent);
                        }
                    }
                }
                if (!improved) return;
            }
        }

        /**
         * Assigns all pixels to the nearest palette entry and keeps the result if it is the best so far.
         */
        private boolean tryEndPoints(int first, int second, boolean transparent) {
            int c0 = expand565(first);
            int c1 = expand565(second);
            colors[0] = c0;
            colors[1] = c1;
            int count;
            if (transparent) {
                colors[2] = mix(c0, c1, 1, 1);
                count = 3;
            } else {
                colors[2] = mix(c0, c1, 2, 1);
                colors[3] = mix(c0, c1, 1, 2);
                count = 4;
            }
            long error = 0;
            for (int i = 0; i < 16; i++) {
                int pixel = block[i];
                if (transparent && pixel >>> 24 < 128) {
                    indices[i] = 3;
                    continue;
                }
                int best = Integer.MAX_VALUE;
                for (int k = 0; k < count; k++) {
                    int r = (pixel >> 16 & 0xFF) - (colors[k] >> 16 & 0xFF);
                    int g = (pixel >> 8 & 0xFF) - (colors[k] >> 8 & 0xFF);
                    int b = (pixel & 0xFF) - (colors[k] & 0xFF);
                    int distance = r * r * RED + g * g * GREEN + b * b * BLUE;
                    if (distance < best) {
                        best = distance;
                        indices[i] = k;
                    }
                }
                error += best;
            }
            if (error >= bestError) {
                return false;
            }
            bestError = error;
            bestColor0 = first;
            bestColor1 = second;
            System.arraycopy(indices, 0, bestIndices, 0, 16);
            return true;
        }

        private static int to565(double r, double g, double b) {
            return quantize(r, 31) << 11 | quantize(g, 63) << 5 | quantize(b, 31);
        }

        private static int quantize(double value, int maximum) {
            return (int) Math.max(0, Math.min(maximum, Math.round(value * maximum / 255)));
        }

        /**
         * Orders the end points for the wanted mode. {@code null} indices mean a fully transparent block.
         */
        private void writeColors(int first, int second, int[] indices, byte[] out, int position) {
            int bits = 0;
            if (indices == null) {
                bits = -1;
            } else {
                boolean swap = threeColors ? first > second : first < second;
                for (int i = 15; i >= 0; i--) {
                    int index = indices[i];
                    if (threeColors) {
                        index = swap && index < 2 ? index ^ 1 : index;
                    } else if (first == second) {
                        index = 0; // would be read as three colours, index 3 as transparent
                    } else if (swap) {
                        index ^= 1; // 0 <-> 1, 2 <-> 3
                    }
                    bits = bits << 2 | index;
                }
                if (swap) {
                    int temporary = first;
                    first = second;
                    second = temporary;
                }
            }
            out[position] = (byte) first;
            out[position + 1] = (byte) (first >> 8);
            out[position + 2] = (byte) second;
            out[position + 3] = (byte) (second >> 8);
            for (int i = 0; i < 4; i++) {
                out[position + 4 + i] = (byte) (bits >> i * 8);
            }
        }

        // ----------
        // Alpha   --
        // ----------

        private void encodeAlpha(byte[] out, int position) {
            int minimum = 255;
            int maximum = 0;
            int innerMinimum = 255;
            int innerMaximum = 0;
            for (int pixel : block) {
                int alpha = pixel >>> 24;
                minimum = Math.min(minimum, alpha);
                maximum = Math.max(maximum, alpha);
                if (alpha != 0 && alpha != 255) {
                    innerMinimum = Math.min(innerMinimum, alpha);
                    innerMaximum = Math.max(innerMaximum, alpha);
                }
            }
            bestError = Long.MAX_VALUE;
            // Eight steps between the extremes ...
            refineAlpha(maximum, minimum);
            // ... or six steps between the inner values plus exact 0 and 255
            if (bestError > 0 && innerMinimum <= innerMaximum) {
                refineAlpha(innerMinimum, innerMaximum);
            } else if (bestError > 0) {
                refineAlpha(0, 255);
            }
            long bits = 0;
            for (int i = 15; i >= 0; i--) {
                bits = bits << 3 | bestIndices[i];
            }
            out[position] = (byte) bestColor0;
            out[position + 1] = (byte) bestColor1;
            for (int i = 0; i < 6; i++) {
                out[position + 2 + i] = (byte) (bits >> i * 8);
            }
        }

        private void refineAlpha(int first, int second) {
            boolean eight = first > second;
            tryAlpha(first, second);
            int range = Math.min(Math.abs(first - second) / 8, 6);
            for (int a = -range; a <= range && bestError > 0; a++) {
                for (int b = -range; b <= range; b++) {
                    int changedFirst = Math.max(0, Math.min(255, first + a));
                    int changedSecond = Math.max(0, Math.min(255, second + b));
                    if (changedFirst > changedSecond == eight) {
                        tryAlpha(changedFirst, changedSecond);
                    }
                }
            }
        }

        private void tryAlpha(int first, int second) {
            alphaPalette(first, second, alphas);
            long error = 0;
            for (int i = 0; i < 16; i++) {
                int alpha = block[i] >>> 24;
                int best = Integer.MAX_VALUE;
                for (int k = 0; k < 8; k++) {
                    int distance = (alpha - alphas[k]) * (alpha - alphas[k]);
                    if (distance < best) {
                        best = distance;
                        indices[i] = k;
                    }
                }
                error += best;
                if (error >= bestError) {
                    return;
                }
            }
            bestError = error;
            bestColor0 = first;
            bestColor1 = second;
            System.arraycopy(indices, 0, bestIndices, 0, 16);
        }
    }
}
