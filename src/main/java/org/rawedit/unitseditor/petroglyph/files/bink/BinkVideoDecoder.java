package org.rawedit.unitseditor.petroglyph.files.bink;

import java.io.IOException;
import java.util.Arrays;
import java.util.TreeMap;

/**
 * Decodes the video frames of a Bink 1 movie into ARGB images. Ported from <i>EaW Advanced</i>.
 * <p>
 * Every frame is coded as planes of 8x8 blocks (Y, U and V in 4:2:0, optionally alpha) that mostly copy or correct
 * blocks of the previous frame, so frames are decoded in order. The original movies have only one key frame; to keep
 * seeking fast the decoder remembers its planes every {@value #SNAPSHOT_INTERVAL} frames and restarts there.
 * <p>
 * Not thread-safe: one decoder per movie and thread.
 */
public final class BinkVideoDecoder {

    private static final int SNAPSHOT_INTERVAL = 90;
    /** Upper limit of the memory used by all snapshots of one movie. */
    private static final long SNAPSHOT_MEMORY = 128L * 1024 * 1024;

    // Block types of revisions f-k
    private static final int SKIP_BLOCK = 0;
    private static final int SCALED_BLOCK = 1;
    private static final int MOTION_BLOCK = 2;
    private static final int RUN_BLOCK = 3;
    private static final int RESIDUE_BLOCK = 4;
    private static final int INTRA_BLOCK = 5;
    private static final int FILL_BLOCK = 6;
    private static final int INTER_BLOCK = 7;
    private static final int PATTERN_BLOCK = 8;
    private static final int RAW_BLOCK = 9;

    /** The block types of revision b (0-8), renumbered to the constants above. */
    private static final int[] LEGACY_BLOCK_TYPES = {
            SKIP_BLOCK, RUN_BLOCK, INTRA_BLOCK, RESIDUE_BLOCK, INTER_BLOCK, FILL_BLOCK, PATTERN_BLOCK, MOTION_BLOCK,
            RAW_BLOCK
    };

    // The bundles of revisions f-k in stream order
    private static final int BLOCK_TYPES = 0;
    private static final int SUB_BLOCK_TYPES = 1;
    private static final int COLORS = 2;
    private static final int PATTERNS = 3;
    private static final int X_MOTION = 4;
    private static final int Y_MOTION = 5;
    private static final int INTRA_DC = 6;
    private static final int INTER_DC = 7;
    private static final int RUNS = 8;
    private static final int BUNDLE_COUNT = 9;
    /** The most values one block takes from each bundle. */
    private static final int[] VALUES_PER_BLOCK = {1, 1, 64, 8, 1, 1, 1, 1, 64};

    // The bundles of revision b in stream order: fixed bit widths, no Huffman coding
    private static final int LEGACY_TYPES = 0;
    private static final int LEGACY_COLORS = 1;
    private static final int LEGACY_PATTERNS = 2;
    private static final int LEGACY_X_MOTION = 3;
    private static final int LEGACY_Y_MOTION = 4;
    private static final int LEGACY_INTRA_DC = 5;
    private static final int LEGACY_INTER_DC = 6;
    private static final int LEGACY_INTRA_QUANT = 7;
    private static final int LEGACY_INTER_QUANT = 8;
    private static final int LEGACY_COEFFICIENTS = 9;
    private static final int LEGACY_BUNDLE_COUNT = 10;
    private static final int[] LEGACY_VALUE_BITS = {4, 8, 8, 5, 5, 11, 11, 4, 4, 7};
    private static final boolean[] LEGACY_SIGNED = {
            false, false, false, true, true, false, true, false, false, false
    };
    private static final int[] LEGACY_VALUES_PER_BLOCK = {1, 64, 8, 1, 1, 1, 1, 1, 1, 1};
    private static final int LEGACY_LENGTH_BITS = 13;

    /** Block type symbols 12-15 repeat the previous type this often. */
    private static final int[] TYPE_RUN_LENGTHS = {4, 8, 12, 32};

    // Constants of the integer inverse DCT in 1/2048
    private static final int IDCT_A1 = 2896;
    private static final int IDCT_A2 = 2217;
    private static final int IDCT_A3 = 3784;
    private static final int IDCT_A4 = -5352;

    /**
     * One 8-bit plane, padded to an even number of blocks so that a 16x16 block in the last column still fits.
     */
    private static final class Plane {
        final int blockWidth;
        final int blockHeight;
        final int stride;
        final int rows;
        final byte[] pixels;

        Plane(int width, int height) {
            blockWidth = (width + 7) / 8;
            blockHeight = (height + 7) / 8;
            stride = ((blockWidth + 1) & ~1) * 8;
            rows = ((blockHeight + 1) & ~1) * 8;
            pixels = new byte[stride * rows];
        }
    }

    private static final class HuffmanTree {
        final int[] symbols = new int[16];
        int codebook;
    }

    /**
     * The values of one kind for a plane, decoded in chunks ahead of the blocks that use them.
     */
    private static final class Bundle {
        final short[] values;
        final HuffmanTree tree = new HuffmanTree();
        int decoded;
        int read;
        int lengthBits;
        boolean exhausted;

        Bundle(int capacity) {
            values = new short[capacity];
        }

        void restart() {
            decoded = 0;
            read = 0;
            exhausted = false;
        }
    }

    /** Thrown internally on damaged data. */
    private static final class CorruptFrameException extends RuntimeException {
        CorruptFrameException(String message) {
            super(message, null, false, false);
        }
    }

    private final BinkFile file;
    private final char revision;
    private final boolean legacy;
    private final int width;
    private final int height;

    /** Two frames of the planes Y, U, V and (optionally) alpha; the current one is the reference of the next. */
    private final Plane[][] frames = new Plane[2][];
    private int current = 0;
    private int nextFrame = 0;
    private final TreeMap<Integer, byte[][]> snapshots = new TreeMap<>();
    private final int maximumSnapshots;

    private final Bundle[] bundles = new Bundle[BUNDLE_COUNT];
    private final Bundle[] legacyBundles = new Bundle[LEGACY_BUNDLE_COUNT];
    private final HuffmanTree[] colorHighTrees = new HuffmanTree[16];
    private int lastColorHigh;

    private BinkBitReader reader;

    // Scratch memory of the block decoding
    private final int[] block = new int[64];
    private final int[] positions = new int[64];
    private final int[] columns = new int[64];
    private final int[] idctRow = new int[8];
    private final byte[] scratch = new byte[64];
    private final int[] listCoefficients = new int[128];
    private final int[] listModes = new int[128];
    private final int[] nonZero = new int[64];

    public BinkVideoDecoder(BinkFile file) {
        this.file = file;
        this.revision = file.revision();
        this.legacy = revision == 'b';
        this.width = file.width();
        this.height = file.height();
        for (int i = 0; i < (legacy ? 1 : 2); i++) {
            Plane[] planes = new Plane[file.hasAlpha() ? 4 : 3];
            planes[0] = new Plane(width, height);
            planes[1] = new Plane((width + 1) / 2, (height + 1) / 2);
            planes[2] = new Plane((width + 1) / 2, (height + 1) / 2);
            if (file.hasAlpha()) {
                planes[3] = new Plane(width, height);
            }
            frames[i] = planes;
        }
        long snapshotSize = 0;
        for (Plane plane : frames[0]) {
            snapshotSize += plane.pixels.length;
        }
        maximumSnapshots = (int) (SNAPSHOT_MEMORY / snapshotSize);

        // A plane uses at most VALUES_PER_BLOCK values per block plus the unused rest of the last chunk
        int blocks = frames[0][0].blockWidth * frames[0][0].blockHeight;
        int[] bits = chunkLengthBits(Math.max(width, 8), frames[0][0].blockWidth);
        for (int i = 0; i < BUNDLE_COUNT; i++) {
            bundles[i] = new Bundle(blocks * VALUES_PER_BLOCK[i] + (1 << bits[i]));
        }
        for (int i = 0; i < 16; i++) {
            colorHighTrees[i] = new HuffmanTree();
        }
        if (legacy) {
            for (int i = 0; i < LEGACY_BUNDLE_COUNT; i++) {
                legacyBundles[i] = new Bundle(blocks * LEGACY_VALUES_PER_BLOCK[i] + (1 << LEGACY_LENGTH_BITS));
                legacyBundles[i].lengthBits = LEGACY_LENGTH_BITS;
            }
        }
    }

    /**
     * Decodes a frame. Continues from the last decoded frame if possible, otherwise restarts at the nearest snapshot or
     * key frame before it.
     *
     * @param frame index of the frame
     * @param argb  receives {@code width * height} straight ARGB pixels, or null to skip the conversion
     *
     * @throws IOException if the frame is damaged
     */
    public void decodeFrame(int frame, int[] argb) throws IOException {
        if (frame < 0 || frame >= file.frameCount()) {
            throw new IOException("Bink frame %d requested, the movie has %d".formatted(frame, file.frameCount()));
        }
        if (frame + 1 != nextFrame) {
            seek(frame);
            while (nextFrame <= frame) {
                try {
                    decodePacket(nextFrame);
                } catch (CorruptFrameException e) {
                    int damaged = nextFrame;
                    restart(0);
                    throw new IOException("Bink frame %d: %s".formatted(damaged, e.getMessage()));
                }
                nextFrame++;
                if (nextFrame % SNAPSHOT_INTERVAL == 0 && snapshots.size() < maximumSnapshots) {
                    snapshots.computeIfAbsent(nextFrame, key -> takeSnapshot());
                }
            }
        }
        if (argb != null) {
            convert(argb);
        }
    }

    /**
     * Moves to the best position from which the frame can be reached.
     */
    private void seek(int frame) {
        int keyFrame = file.keyFrameAtOrBefore(frame);
        var snapshot = snapshots.floorEntry(frame);
        int best = snapshot != null && snapshot.getKey() > keyFrame ? snapshot.getKey() : keyFrame;
        if (nextFrame <= frame && nextFrame >= best) {
            return;
        }
        restart(keyFrame);
        if (best != keyFrame) {
            for (int i = 0; i < frames[0].length; i++) {
                System.arraycopy(snapshot.getValue()[i], 0, frames[0][i].pixels, 0, frames[0][i].pixels.length);
            }
            nextFrame = best;
        }
    }

    private byte[][] takeSnapshot() {
        Plane[] planes = frames[current];
        byte[][] copy = new byte[planes.length][];
        for (int i = 0; i < planes.length; i++) {
            copy[i] = planes[i].pixels.clone();
        }
        return copy;
    }

    private void restart(int frame) {
        for (Plane[] planes : frames) {
            if (planes == null) continue;
            for (Plane plane : planes) {
                Arrays.fill(plane.pixels, (byte) 0);
            }
        }
        current = 0;
        nextFrame = frame;
    }

    // ----------
    // Frames  --
    // ----------

    private void decodePacket(int index) {
        BinkFile.Packet packet = file.videoPacket(index);
        if (packet.size() == 0) {
            throw new CorruptFrameException("the frame has no video data");
        }
        reader = new BinkBitReader(file.data(), packet.offset(), packet.size());
        Plane[] reference = frames[current];
        Plane[] target = frames[legacy ? 0 : current ^ 1];
        if (file.hasAlpha()) {
            if (revision >= 'i') {
                reader.skip(32); // unused field before each of alpha and luma
            }
            decodePlane(target[3], reference[3], width);
        }
        if (revision >= 'i') {
            reader.skip(32);
        }
        // From revision h on, V is stored before U
        int[] order = revision >= 'h' ? new int[]{0, 2, 1} : new int[]{0, 1, 2};
        for (int i = 0; i < 3; i++) {
            int plane = order[i];
            if (legacy) {
                decodeLegacyPlane(target[plane], index == 0);
            } else {
                decodePlane(target[plane], reference[plane], plane == 0 ? width : width >> 1);
            }
            if (reader.isAtEnd()) {
                // The packet ends early: the remaining planes keep the previous image
                for (int rest = i + 1; rest < 3 && !legacy; rest++) {
                    byte[] source = reference[order[rest]].pixels;
                    System.arraycopy(source, 0, target[order[rest]].pixels, 0, source.length);
                }
                break;
            }
        }
        current = legacy ? 0 : current ^ 1;
    }

    /**
     * YCbCr (BT.601, limited range) to ARGB; each 2x2 block shares its chroma sample.
     */
    private void convert(int[] argb) {
        Plane[] planes = frames[current];
        byte[] luma = planes[0].pixels;
        byte[] blue = planes[1].pixels;
        byte[] red = planes[2].pixels;
        byte[] alpha = file.hasAlpha() ? planes[3].pixels : null;
        for (int y = 0; y < height; y++) {
            int lumaRow = y * planes[0].stride;
            int chromaRow = (y >> 1) * planes[1].stride;
            int out = y * width;
            for (int x = 0; x < width; x++) {
                int c = 298 * Math.max((luma[lumaRow + x] & 0xFF) - 16, 0) + 128;
                int u = (blue[chromaRow + (x >> 1)] & 0xFF) - 128;
                int v = (red[chromaRow + (x >> 1)] & 0xFF) - 128;
                int r = clamp((c + 409 * v) >> 8);
                int g = clamp((c - 100 * u - 208 * v) >> 8);
                int b = clamp((c + 516 * u) >> 8);
                int a = alpha == null ? 0xFF : alpha[lumaRow + x] & 0xFF;
                argb[out + x] = a << 24 | r << 16 | g << 8 | b;
            }
        }
    }

    private static int clamp(int value) {
        return value < 0 ? 0 : Math.min(value, 255);
    }

    /**
     * A copy of a decoded plane without padding (0 = Y, 1 = U, 2 = V, 3 = alpha), used to verify the decoder.
     */
    byte[] copyPlane(int index) {
        Plane plane = frames[current][index];
        boolean chroma = index == 1 || index == 2;
        int w = chroma ? (width + 1) / 2 : width;
        int h = chroma ? (height + 1) / 2 : height;
        byte[] copy = new byte[w * h];
        for (int y = 0; y < h; y++) {
            System.arraycopy(plane.pixels, y * plane.stride, copy, y * w, w);
        }
        return copy;
    }

    // -----------
    // Bundles  --
    // -----------

    private static int bitWidth(int value) {
        return 32 - Integer.numberOfLeadingZeros(value);
    }

    /**
     * The bit length of every bundle's chunk count for a plane.
     */
    private static int[] chunkLengthBits(int width, int blockWidth) {
        int aligned = (width + 7) & ~7;
        int perBlock = bitWidth((aligned >> 3) + 511);
        int[] lengths = new int[BUNDLE_COUNT];
        Arrays.fill(lengths, perBlock);
        lengths[SUB_BLOCK_TYPES] = bitWidth((aligned >> 4) + 511);
        lengths[COLORS] = bitWidth(blockWidth * 64 + 511);
        lengths[PATTERNS] = bitWidth(blockWidth * 8 + 511);
        lengths[RUNS] = bitWidth(blockWidth * 48 + 511);
        return lengths;
    }

    private void readTree(HuffmanTree tree) {
        int[] symbols = tree.symbols;
        tree.codebook = reader.read(4);
        if (tree.codebook == 0) {
            for (int i = 0; i < 16; i++) {
                symbols[i] = i;
            }
            return;
        }
        if (reader.readBit()) {
            // The first symbols explicitly, then the unused ones in ascending order
            boolean[] used = new boolean[16];
            int last = reader.read(3);
            for (int i = 0; i <= last; i++) {
                symbols[i] = reader.read(4);
                used[symbols[i]] = true;
            }
            for (int symbol = 0; symbol < 16 && last < 15; symbol++) {
                if (!used[symbol]) {
                    symbols[++last] = symbol;
                }
            }
            return;
        }
        // A merge sort driven by the stream: one bit per output symbol chooses the run it comes from
        int[] input = new int[16];
        int[] output = new int[16];
        for (int i = 0; i < 16; i++) {
            input[i] = i;
        }
        int passes = reader.read(2);
        for (int pass = 0; pass <= passes; pass++) {
            int size = 1 << pass;
            for (int start = 0; start < 16; start += size * 2) {
                int left = start;
                int right = start + size;
                int leftEnd = right;
                int rightEnd = right + size;
                int target = start;
                while (left < leftEnd && right < rightEnd) {
                    output[target++] = reader.readBit() ? input[right++] : input[left++];
                }
                while (left < leftEnd) {
                    output[target++] = input[left++];
                }
                while (right < rightEnd) {
                    output[target++] = input[right++];
                }
            }
            int[] swap = input;
            input = output;
            output = swap;
        }
        System.arraycopy(input, 0, symbols, 0, 16);
    }

    private int decodeSymbol(HuffmanTree tree) {
        int entry = BinkTables.huffmanLookup(tree.codebook)[reader.peek(7)];
        reader.skip(entry >> 8);
        return tree.symbols[entry & 0xFF];
    }

    private int take(Bundle bundle) {
        if (bundle.read >= bundle.decoded) {
            throw new CorruptFrameException("a block uses more values than its bundle holds");
        }
        return bundle.values[bundle.read++];
    }

    private void initializeBundles(int width, int blockWidth) {
        int[] bits = chunkLengthBits(width, blockWidth);
        for (int i = 0; i < BUNDLE_COUNT; i++) {
            Bundle bundle = bundles[i];
            bundle.lengthBits = bits[i];
            if (i == COLORS) {
                for (HuffmanTree tree : colorHighTrees) {
                    readTree(tree);
                }
                lastColorHigh = 0;
            }
            if (i != INTRA_DC && i != INTER_DC) {
                readTree(bundle.tree);
            }
            bundle.restart();
        }
    }

    /**
     * Reads the length of the next chunk if the bundle needs one; 0 when there is nothing to read.
     */
    private int startChunk(Bundle bundle, boolean blockTypes) {
        if (bundle.exhausted || bundle.decoded > bundle.read) {
            return 0;
        }
        int count = reader.read(bundle.lengthBits);
        if (count != 0 && blockTypes && revision == 'k') {
            count ^= 0xBB; // revision k obfuscates these lengths (unverified: no such file at hand)
        }
        if (count == 0) {
            bundle.exhausted = true;
            return 0;
        }
        if (count > bundle.values.length - bundle.decoded) {
            throw new CorruptFrameException("a bundle chunk is larger than the plane can use");
        }
        return count;
    }

    private static void fill(Bundle bundle, int count, int value) {
        Arrays.fill(bundle.values, bundle.decoded, bundle.decoded + count, (short) value);
        bundle.decoded += count;
    }

    private void readBlockTypes(Bundle bundle) {
        int count = startChunk(bundle, true);
        if (count == 0) {
            return;
        }
        if (reader.readBit()) {
            fill(bundle, count, reader.read(4));
            return;
        }
        int end = bundle.decoded + count;
        int last = 0;
        while (bundle.decoded < end) {
            int symbol = decodeSymbol(bundle.tree);
            if (symbol < 12) {
                last = symbol;
                bundle.values[bundle.decoded++] = (short) symbol;
                continue;
            }
            int run = TYPE_RUN_LENGTHS[symbol - 12];
            if (run > end - bundle.decoded) {
                throw new CorruptFrameException("a block type run ends behind its chunk");
            }
            fill(bundle, run, last);
        }
    }

    private int readColor(Bundle bundle) {
        // The high nibble comes from the tree chosen by the previous colour's high nibble
        lastColorHigh = decodeSymbol(colorHighTrees[lastColorHigh]);
        int value = lastColorHigh << 4 | decodeSymbol(bundle.tree);
        if (revision < 'i') {
            // Before revision i colours are stored in sign-magnitude around 128
            int sign = (byte) value >> 7;
            value = ((value & 0x7F) ^ sign) - sign + 0x80;
        }
        return value;
    }

    private void readColors(Bundle bundle) {
        int count = startChunk(bundle, false);
        if (count == 0) {
            return;
        }
        if (reader.readBit()) {
            fill(bundle, count, readColor(bundle));
            return;
        }
        for (int i = 0; i < count; i++) {
            bundle.values[bundle.decoded++] = (short) readColor(bundle);
        }
    }

    private void readPatterns(Bundle bundle) {
        int count = startChunk(bundle, false);
        for (int i = 0; i < count; i++) {
            int low = decodeSymbol(bundle.tree);
            int high = decodeSymbol(bundle.tree);
            bundle.values[bundle.decoded++] = (short) (low | high << 4);
        }
    }

    private void readMotion(Bundle bundle) {
        int count = startChunk(bundle, false);
        if (count == 0) {
            return;
        }
        if (reader.readBit()) {
            fill(bundle, count, reader.applySign(reader.read(4)));
            return;
        }
        for (int i = 0; i < count; i++) {
            bundle.values[bundle.decoded++] = (short) reader.applySign(decodeSymbol(bundle.tree));
        }
    }

    /**
     * DC values: the first raw, the rest as deltas in groups of up to eight with a common bit width.
     */
    private void readDc(Bundle bundle, boolean signed) {
        int count = startChunk(bundle, false);
        if (count == 0) {
            return;
        }
        int value = reader.read(signed ? 10 : 11);
        if (signed) {
            value = reader.applySign(value);
        }
        int end = bundle.decoded + count;
        bundle.values[bundle.decoded++] = (short) value;
        while (bundle.decoded < end) {
            int group = Math.min(end - bundle.decoded, 8);
            int bits = reader.read(4);
            if (bits == 0) {
                fill(bundle, group, value);
                continue;
            }
            for (int i = 0; i < group; i++) {
                value += reader.applySign(reader.read(bits));
                if (value != (short) value) {
                    throw new CorruptFrameException("a DC value leaves the 16-bit range");
                }
                bundle.values[bundle.decoded++] = (short) value;
            }
        }
    }

    private void readRuns(Bundle bundle) {
        int count = startChunk(bundle, false);
        if (count == 0) {
            return;
        }
        if (reader.readBit()) {
            fill(bundle, count, reader.read(4));
            return;
        }
        for (int i = 0; i < count; i++) {
            bundle.values[bundle.decoded++] = (short) decodeSymbol(bundle.tree);
        }
    }

    // ---------
    // Blocks --
    // ---------

    private void copyBlock(Plane reference, Plane target, int x, int y, int sourceX, int sourceY) {
        if (sourceX < 0 || sourceY < 0 || sourceX > reference.stride - 8 || sourceY > reference.rows - 8) {
            throw new CorruptFrameException("a motion vector points outside the previous frame");
        }
        int source = sourceY * reference.stride + sourceX;
        int destination = y * target.stride + x;
        if (reference == target) {
            // Revision b predicts inside the plane being decoded, the areas may overlap
            for (int row = 0; row < 8; row++) {
                System.arraycopy(reference.pixels, source + row * reference.stride, scratch, row * 8, 8);
            }
            putScratch(target, destination);
            return;
        }
        for (int row = 0; row < 8; row++) {
            System.arraycopy(reference.pixels, source, target.pixels, destination, 8);
            source += reference.stride;
            destination += target.stride;
        }
    }

    private void putScratch(Plane target, int destination) {
        for (int row = 0; row < 8; row++) {
            System.arraycopy(scratch, row * 8, target.pixels, destination + row * target.stride, 8);
        }
    }

    private void motionCopy(Plane reference, Plane target, int x, int y) {
        int offsetX = take(bundles[X_MOTION]);
        int offsetY = take(bundles[Y_MOTION]);
        copyBlock(reference, target, x, y, x + offsetX, y + offsetY);
    }

    /**
     * A run block: one of 16 scan patterns filled in runs of one repeated colour or of single colours.
     */
    private void runValues(byte[] target, int destination, int stride) {
        int[] patterns = BinkTables.patterns();
        int pattern = reader.read(4) * 64;
        Bundle colors = legacy ? legacyBundles[LEGACY_COLORS] : bundles[COLORS];
        int filled = 0;
        do {
            // Revision b stores the runs in the stream, behind the repeat flag
            boolean repeat = legacy && reader.readBit();
            int run = legacy ? reader.read(BinkTables.legacyRunBits(filled)) + 1 : take(bundles[RUNS]) + 1;
            if (filled + run > 64) {
                throw new CorruptFrameException("a run leaves its block");
            }
            if (!legacy) {
                repeat = reader.readBit();
            }
            byte value = repeat ? (byte) take(colors) : 0;
            for (int i = 0; i < run; i++) {
                int pixel = patterns[pattern + filled++];
                target[destination + (pixel >> 3) * stride + (pixel & 7)] = repeat ? value : (byte) take(colors);
            }
        } while (filled < 63);
        if (filled == 63) {
            int pixel = patterns[pattern + 63];
            target[destination + (pixel >> 3) * stride + (pixel & 7)] = (byte) take(colors);
        }
    }

    private void patternValues(Bundle colors, Bundle patterns, byte[] target, int destination, int stride) {
        byte first = (byte) take(colors);
        byte second = (byte) take(colors);
        for (int row = 0; row < 8; row++) {
            int bits = take(patterns);
            for (int column = 0; column < 8; column++, bits >>= 1) {
                target[destination + row * stride + column] = (bits & 1) != 0 ? second : first;
            }
        }
    }

    private void rawValues(Bundle colors, byte[] target, int destination, int stride) {
        for (int row = 0; row < 8; row++) {
            for (int column = 0; column < 8; column++) {
                target[destination + row * stride + column] = (byte) take(colors);
            }
        }
    }

    private static void fillPixels(Plane target, int destination, int size, int value) {
        for (int row = 0; row < size; row++) {
            int start = destination + row * target.stride;
            Arrays.fill(target.pixels, start, start + size, (byte) value);
        }
    }

    /**
     * Reads a DCT block (DC from its bundle, AC from the stream) into {@link #block} and transforms it.
     */
    private void dctBlock(boolean intra) {
        Arrays.fill(block, 0);
        int quantizer;
        int count;
        if (legacy) {
            block[0] = take(legacyBundles[intra ? LEGACY_INTRA_DC : LEGACY_INTER_DC]);
            quantizer = take(legacyBundles[intra ? LEGACY_INTRA_QUANT : LEGACY_INTER_QUANT]) & 15;
            count = readDctCoefficients();
        } else {
            block[0] = take(bundles[intra ? INTRA_DC : INTER_DC]);
            count = readDctCoefficients();
            quantizer = reader.read(4);
        }
        int[] factors = BinkTables.quantizers(intra, legacy);
        int[] scan = BinkTables.scan();
        int base = quantizer * 64;
        // 32-bit wrap-around arithmetic, as the codec does it
        block[0] = block[0] * factors[base] >> 11;
        for (int i = 0; i < count; i++) {
            int position = positions[i];
            block[scan[position]] = block[scan[position]] * factors[base + position] >> 11;
        }
        inverseDct();
    }

    private int readValue(int bits) {
        if (bits == 0) {
            return reader.readBit() ? -1 : 1;
        }
        int magnitude = reader.read(bits) | 1 << bits;
        return reader.readBit() ? -magnitude : magnitude;
    }

    /**
     * Reads the AC coefficients: groups of 20, 16 or 4 positions are signalled bit plane by bit plane, from the highest
     * magnitude down, and split when they hold a coefficient of the current magnitude.
     *
     * @return the number of coded positions written to {@link #positions}
     */
    private int readDctCoefficients() {
        int[] coefficients = listCoefficients;
        int[] modes = listModes;
        int[] scan = BinkTables.scan();
        int listStart = 64;
        int listEnd = 64;
        coefficients[listEnd] = 4;
        modes[listEnd++] = 0;
        coefficients[listEnd] = 24;
        modes[listEnd++] = 0;
        coefficients[listEnd] = 44;
        modes[listEnd++] = 0;
        for (int i = 1; i <= 3; i++) {
            coefficients[listEnd] = i;
            modes[listEnd++] = 3;
        }
        int count = 0;
        for (int bits = reader.read(4) - 1; bits >= 0; bits--) {
            int position = listStart;
            while (position < listEnd) {
                if ((modes[position] | coefficients[position]) == 0 || !reader.readBit()) {
                    position++;
                    continue;
                }
                int coefficient = coefficients[position];
                int mode = modes[position];
                if (mode == 1) {
                    // A group of 16 splits into four groups of four, the entry is tested again
                    modes[position] = 2;
                    for (int group = 0; group < 3; group++) {
                        coefficient += 4;
                        coefficients[listEnd] = coefficient;
                        modes[listEnd++] = 2;
                    }
                    continue;
                }
                if (mode == 3) {
                    block[scan[coefficient]] = readValue(bits);
                    positions[count++] = coefficient;
                    coefficients[position] = 0;
                    modes[position] = 0;
                    position++;
                    continue;
                }
                if (mode == 0) {
                    // A group of 20: its first four are tested now, the entry stays as a group of 16
                    coefficients[position] = coefficient + 4;
                    modes[position] = 1;
                } else {
                    coefficients[position] = 0;
                    modes[position] = 0;
                    position++;
                }
                for (int i = 0; i < 4; i++, coefficient++) {
                    if (reader.readBit()) {
                        coefficients[--listStart] = coefficient;
                        modes[listStart] = 3;
                    } else {
                        block[scan[coefficient]] = readValue(bits);
                        positions[count++] = coefficient;
                    }
                }
            }
        }
        return count;
    }

    /**
     * Reads the correction of a residue block: powers of two refined bit plane by bit plane, until {@code masks + 1}
     * bits are set.
     */
    private void readResidue(int masks) {
        Arrays.fill(block, 0);
        int[] coefficients = listCoefficients;
        int[] modes = listModes;
        int[] scan = BinkTables.scan();
        int nonZeroCount = 0;
        int listStart = 64;
        int listEnd = 64;
        coefficients[listEnd] = 4;
        modes[listEnd++] = 0;
        coefficients[listEnd] = 24;
        modes[listEnd++] = 0;
        coefficients[listEnd] = 44;
        modes[listEnd++] = 0;
        coefficients[listEnd] = 0;
        modes[listEnd++] = 2;
        for (int mask = 1 << reader.read(3); mask != 0; mask >>= 1) {
            for (int i = 0; i < nonZeroCount; i++) {
                if (!reader.readBit()) {
                    continue;
                }
                int element = nonZero[i];
                block[element] += block[element] < 0 ? -mask : mask;
                if (--masks < 0) {
                    return;
                }
            }
            int position = listStart;
            while (position < listEnd) {
                if ((modes[position] | coefficients[position]) == 0 || !reader.readBit()) {
                    position++;
                    continue;
                }
                int coefficient = coefficients[position];
                int mode = modes[position];
                if (mode == 1) {
                    modes[position] = 2;
                    for (int group = 0; group < 3; group++) {
                        coefficient += 4;
                        coefficients[listEnd] = coefficient;
                        modes[listEnd++] = 2;
                    }
                    continue;
                }
                if (mode == 3) {
                    nonZero[nonZeroCount++] = scan[coefficient];
                    block[scan[coefficient]] = reader.readBit() ? -mask : mask;
                    coefficients[position] = 0;
                    modes[position] = 0;
                    position++;
                    if (--masks < 0) {
                        return;
                    }
                    continue;
                }
                if (mode == 0) {
                    coefficients[position] = coefficient + 4;
                    modes[position] = 1;
                } else {
                    coefficients[position] = 0;
                    modes[position] = 0;
                    position++;
                }
                for (int i = 0; i < 4; i++, coefficient++) {
                    if (reader.readBit()) {
                        coefficients[--listStart] = coefficient;
                        modes[listStart] = 3;
                    } else {
                        nonZero[nonZeroCount++] = scan[coefficient];
                        block[scan[coefficient]] = reader.readBit() ? -mask : mask;
                        if (--masks < 0) {
                            return;
                        }
                    }
                }
            }
        }
    }

    private static void idctPass(int[] in, int start, int step, int[] out, int outStart) {
        int s0 = in[start];
        int s1 = in[start + step];
        int s2 = in[start + 2 * step];
        int s3 = in[start + 3 * step];
        int s4 = in[start + 4 * step];
        int s5 = in[start + 5 * step];
        int s6 = in[start + 6 * step];
        int s7 = in[start + 7 * step];
        int a0 = s0 + s4;
        int a1 = s0 - s4;
        int a2 = s2 + s6;
        int a3 = (s2 - s6) * IDCT_A1 >> 11;
        int a4 = s5 + s3;
        int a5 = s5 - s3;
        int a6 = s1 + s7;
        int a7 = s1 - s7;
        int b0 = a4 + a6;
        int b1 = (a5 + a7) * IDCT_A3 >> 11;
        int b2 = (a5 * IDCT_A4 >> 11) - b0 + b1;
        int b3 = ((a6 - a4) * IDCT_A1 >> 11) - b2;
        int b4 = (a7 * IDCT_A2 >> 11) + b3 - b1;
        out[outStart] = a0 + a2 + b0;
        out[outStart + step] = a1 + a3 - a2 + b2;
        out[outStart + 2 * step] = a1 - a3 + a2 + b3;
        out[outStart + 3 * step] = a0 - a2 - b4;
        out[outStart + 4 * step] = a0 - a2 + b4;
        out[outStart + 5 * step] = a1 - a3 + a2 - b3;
        out[outStart + 6 * step] = a1 + a3 - a2 - b2;
        out[outStart + 7 * step] = a0 + a2 - b0;
    }

    /**
     * The inverse transform of {@link #block} in place: columns, then rows.
     */
    private void inverseDct() {
        for (int column = 0; column < 8; column++) {
            int ac = 0;
            for (int row = 1; row < 8; row++) {
                ac |= block[row * 8 + column];
            }
            if (ac == 0) {
                for (int row = 0; row < 8; row++) {
                    columns[row * 8 + column] = block[column];
                }
            } else {
                idctPass(block, column, 8, columns, column);
            }
        }
        for (int line = 0; line < 8; line++) {
            idctPass(columns, line * 8, 1, idctRow, 0);
            for (int column = 0; column < 8; column++) {
                block[line * 8 + column] = (idctRow[column] + 0x7F) >> 8;
            }
        }
    }

    /**
     * Writes {@link #block}. The codec stores the low byte without clamping.
     */
    private void putBlock(byte[] target, int destination, int stride) {
        for (int row = 0; row < 8; row++) {
            for (int column = 0; column < 8; column++) {
                target[destination + row * stride + column] = (byte) block[row * 8 + column];
            }
        }
    }

    private void addBlock(Plane target, int destination) {
        for (int row = 0; row < 8; row++) {
            for (int column = 0; column < 8; column++) {
                target.pixels[destination + row * target.stride + column] += (byte) block[row * 8 + column];
            }
        }
    }

    /**
     * A 16x16 block: an 8x8 block of its own sub-type, doubled.
     */
    private void decodeScaledBlock(Plane target, int destination) {
        switch (take(bundles[SUB_BLOCK_TYPES])) {
            case FILL_BLOCK -> {
                fillPixels(target, destination, 16, take(bundles[COLORS]));
                return;
            }
            case RUN_BLOCK -> runValues(scratch, 0, 8);
            case INTRA_BLOCK -> {
                dctBlock(true);
                putBlock(scratch, 0, 8);
            }
            case PATTERN_BLOCK -> patternValues(bundles[COLORS], bundles[PATTERNS], scratch, 0, 8);
            case RAW_BLOCK -> rawValues(bundles[COLORS], scratch, 0, 8);
            default -> throw new CorruptFrameException("invalid sub-block type of a 16x16 block");
        }
        for (int row = 0; row < 16; row++) {
            for (int column = 0; column < 16; column++) {
                target.pixels[destination + row * target.stride + column] = scratch[(row >> 1) * 8 + (column >> 1)];
            }
        }
    }

    private void checkOverrun() {
        if (reader.isOverrun()) {
            throw new CorruptFrameException("the video packet ends inside a plane");
        }
    }

    private void decodePlane(Plane target, Plane reference, int width) {
        if (revision == 'k' && reader.readBit()) {
            // A whole plane of one value (unverified: no such file at hand)
            Arrays.fill(target.pixels, (byte) reader.read(8));
            reader.alignTo32Bits();
            return;
        }
        initializeBundles(Math.max(width, 8), target.blockWidth);
        for (int blockY = 0; blockY < target.blockHeight; blockY++) {
            readBlockTypes(bundles[BLOCK_TYPES]);
            readBlockTypes(bundles[SUB_BLOCK_TYPES]);
            readColors(bundles[COLORS]);
            readPatterns(bundles[PATTERNS]);
            readMotion(bundles[X_MOTION]);
            readMotion(bundles[Y_MOTION]);
            readDc(bundles[INTRA_DC], false);
            readDc(bundles[INTER_DC], true);
            readRuns(bundles[RUNS]);
            checkOverrun();
            int y = blockY * 8;
            for (int blockX = 0; blockX < target.blockWidth; blockX++) {
                int x = blockX * 8;
                int type = take(bundles[BLOCK_TYPES]);
                if ((blockY & 1) != 0 && type == SCALED_BLOCK) {
                    blockX++; // the lower half of the 16x16 block decoded one row above
                    continue;
                }
                int destination = y * target.stride + x;
                switch (type) {
                    case SKIP_BLOCK -> copyBlock(reference, target, x, y, x, y);
                    case SCALED_BLOCK -> {
                        decodeScaledBlock(target, destination);
                        blockX++;
                    }
                    case MOTION_BLOCK -> motionCopy(reference, target, x, y);
                    case RUN_BLOCK -> runValues(target.pixels, destination, target.stride);
                    case RESIDUE_BLOCK -> {
                        motionCopy(reference, target, x, y);
                        readResidue(reader.read(7));
                        addBlock(target, destination);
                    }
                    case INTRA_BLOCK -> {
                        dctBlock(true);
                        putBlock(target.pixels, destination, target.stride);
                    }
                    case FILL_BLOCK -> fillPixels(target, destination, 8, take(bundles[COLORS]));
                    case INTER_BLOCK -> {
                        motionCopy(reference, target, x, y);
                        dctBlock(false);
                        addBlock(target, destination);
                    }
                    case PATTERN_BLOCK -> patternValues(bundles[COLORS], bundles[PATTERNS], target.pixels,
                            destination, target.stride);
                    case RAW_BLOCK -> rawValues(bundles[COLORS], target.pixels, destination, target.stride);
                    default -> throw new CorruptFrameException("unknown block type");
                }
            }
        }
        checkOverrun();
        reader.alignTo32Bits();
    }

    // -------------
    // Revision b --
    // -------------

    private void readLegacyRow() {
        for (int i = 0; i < LEGACY_BUNDLE_COUNT; i++) {
            Bundle bundle = legacyBundles[i];
            int count = startChunk(bundle, false);
            int bits = LEGACY_VALUE_BITS[i];
            int bias = LEGACY_SIGNED[i] ? 1 << (bits - 1) : 0;
            for (int value = 0; value < count; value++) {
                bundle.values[bundle.decoded++] = (short) (reader.read(bits) - bias);
            }
        }
    }

    /**
     * Revision b predicts inside the plane being decoded; a source outside it leaves the block as it is.
     */
    private void legacyCopy(Plane plane, int x, int y, int bias) {
        int sourceX = x + take(legacyBundles[LEGACY_X_MOTION]);
        int sourceY = y + take(legacyBundles[LEGACY_Y_MOTION]) + bias;
        if (sourceX >= 0 && sourceY >= 0
                && sourceX <= (plane.blockWidth - 1) * 8 && sourceY <= (plane.blockHeight - 1) * 8) {
            copyBlock(plane, plane, x, y, sourceX, sourceY);
        }
    }

    /**
     * Decodes a plane of revision b (unverified: the original games have no such file).
     */
    private void decodeLegacyPlane(Plane plane, boolean firstFrame) {
        for (Bundle bundle : legacyBundles) {
            bundle.restart();
        }
        Bundle colors = legacyBundles[LEGACY_COLORS];
        int bias = firstFrame ? -15 : 0;
        for (int blockY = 0; blockY < plane.blockHeight; blockY++) {
            readLegacyRow();
            checkOverrun();
            int y = blockY * 8;
            for (int blockX = 0; blockX < plane.blockWidth; blockX++) {
                int x = blockX * 8;
                int destination = y * plane.stride + x;
                int type = take(legacyBundles[LEGACY_TYPES]);
                if (type >= LEGACY_BLOCK_TYPES.length) {
                    throw new CorruptFrameException("unknown block type");
                }
                switch (LEGACY_BLOCK_TYPES[type]) {
                    case SKIP_BLOCK -> {
                        // Nothing to do, there is only one buffer
                    }
                    case RUN_BLOCK -> runValues(plane.pixels, destination, plane.stride);
                    case INTRA_BLOCK -> {
                        dctBlock(true);
                        putBlock(plane.pixels, destination, plane.stride);
                    }
                    case RESIDUE_BLOCK -> {
                        legacyCopy(plane, x, y, bias);
                        readResidue(take(legacyBundles[LEGACY_COEFFICIENTS]));
                        addBlock(plane, destination);
                    }
                    case INTER_BLOCK -> {
                        legacyCopy(plane, x, y, bias);
                        dctBlock(false);
                        addBlock(plane, destination);
                    }
                    case FILL_BLOCK -> fillPixels(plane, destination, 8, take(colors));
                    case PATTERN_BLOCK -> patternValues(colors, legacyBundles[LEGACY_PATTERNS], plane.pixels,
                            destination, plane.stride);
                    case MOTION_BLOCK -> legacyCopy(plane, x, y, bias);
                    case RAW_BLOCK -> rawValues(colors, plane.pixels, destination, plane.stride);
                    default -> throw new CorruptFrameException("unknown block type");
                }
            }
        }
        checkOverrun();
        reader.alignTo32Bits();
    }
}
