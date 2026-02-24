package org.rawedit.ai.rag;

import ai.djl.MalformedModelException;
import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.djl.inference.Predictor;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDList;
import ai.djl.ndarray.NDManager;
import ai.djl.repository.zoo.Criteria;
import ai.djl.repository.zoo.ModelNotFoundException;
import ai.djl.repository.zoo.ZooModel;
import ai.djl.translate.Batchifier;
import ai.djl.translate.Translator;
import ai.djl.translate.TranslatorContext;
import ai.djl.util.Progress;
import javafx.application.Platform;
import javafx.stage.Window;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Local embedding engine powered by DJL + ONNX Runtime.
 *
 * <p>Uses {@code sentence-transformers/all-MiniLM-L6-v2} (~90 MB, downloaded once and cached).
 * Runs entirely on CPU inside the JVM</p>
 *
 * <h2>Lifecycle</h2>
 * Call {@link #initialize()} once before use. Call {@link #close()} on application shutdown. The engine is thread-safe
 * for concurrent embedding calls.
 */
public class EmbeddingEngine implements AutoCloseable {

    private static final Logger log = Logger.getClientInstance();

    private static final String MODEL_URL =
            "djl://ai.djl.huggingface.onnxruntime/sentence-transformers/all-MiniLM-L6-v2";

    /**
     * Output dimensionality of all-MiniLM-L6-v2.
     */
    public static final int DIMENSIONS = 384;

    private ZooModel<String[], float[][]> model;
    private Predictor<String[], float[][]> predictor;
    private boolean initialized = false;

    // ----------------
    // Lifecycle ------
    // ----------------

    /**
     * Initializes the embedding model. Downloads on first call (~90 MB), then uses cache. Blocks until ready – call
     * from a background thread.
     *
     * @throws IOException if model cannot be loaded
     */
    public synchronized void initialize() throws IOException {
        if (initialized) return;

        log.info("EmbeddingEngine: Loading all-MiniLM-L6-v2 (first run may download ~90 MB)...");

        try {
            AtomicReference<ProgressNotification> notification = new AtomicReference<>();
            if (!Window.getWindows().isEmpty()) Platform.runLater(() -> {
                notification.set(ProgressNotificationManager.getInstance()
                        .createNotification(EmbeddingEngine.class.getSimpleName(), "Downloading Embedding Model..."));
                if (notification.get() != null) notification.get().setIndeterminate(false);
            });

            Criteria<String[], float[][]> criteria = Criteria.builder()
                    .setTypes(String[].class, float[][].class)
                    .optModelUrls(MODEL_URL)
                    .optTranslator(new SentenceTransformerTranslator())
                    .optProgress(new DjlProgressAdapter(p -> {
                        if (notification.get() != null && !Window.getWindows().isEmpty()) {
                            Platform.runLater(() -> {
                                notification.get().setMessage("%.1f/%.1f%%".formatted(p, 100f));
                                notification.get().setProgress(p);
                            });
                        }
                    }))
                    .build();

            model = criteria.loadModel();
            predictor = model.newPredictor();
            initialized = true;
            log.info("EmbeddingEngine: Ready.");

            if (!Window.getWindows().isEmpty()) Platform.runLater(
                    () -> ProgressNotificationManager.getInstance().removeNotification(notification.get().getId())
            );
        } catch (ModelNotFoundException | MalformedModelException e) {
            throw new IOException("Failed to load embedding model: " + e.getMessage(), e);
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    // ----------------
    // Embedding ------
    // ----------------

    /**
     * Embeds a single text string into a float vector of length {@link #DIMENSIONS}.
     *
     * @param text the text to embed
     *
     * @return normalized embedding vector
     */
    public float[] embed(String text) throws Exception {
        ensureInitialized();
        float[][] result = predictor.predict(new String[]{text});
        return result[0];
    }

    /**
     * Embeds a batch of texts. More efficient than calling {@link #embed(String)} repeatedly.
     *
     * @param texts list of texts to embed
     *
     * @return list of embedding vectors, same order as input
     */
    public List<float[]> embedBatch(List<String> texts) throws Exception {
        ensureInitialized();
        String[] input = texts.toArray(new String[0]);
        float[][] result = predictor.predict(input);
        List<float[]> out = new ArrayList<>(result.length);
        Collections.addAll(out, result);
        return out;
    }

    /**
     * Computes cosine similarity between two vectors. Returns value in [-1, 1].
     */
    public static float cosineSimilarity(float[] a, float[] b) {
        float dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) return 0;
        return dot / (float) (Math.sqrt(normA) * Math.sqrt(normB));
    }

    @Override
    public synchronized void close() {
        if (predictor != null) predictor.close();
        if (model != null) model.close();
        initialized = false;
    }

    private void ensureInitialized() {
        if (!initialized) throw new IllegalStateException(
                "EmbeddingEngine not initialized. Call initialize() first.");
    }

    // --------------------------------
    // DJL Translator (internal) ------
    // --------------------------------

    /**
     * Translates String[] input → float[][] output for the sentence-transformers ONNX model. Performs mean pooling over
     * token embeddings followed by L2 normalization.
     */
    private static class SentenceTransformerTranslator implements Translator<String[], float[][]> {

        private HuggingFaceTokenizer tokenizer;

        @Override
        public void prepare(TranslatorContext ctx) throws IOException {
            tokenizer = HuggingFaceTokenizer.newInstance("sentence-transformers/all-MiniLM-L6-v2",
                    java.util.Map.of("padding", "true", "truncation", "true", "maxLength", "512"));
        }

        @Override
        public NDList processInput(TranslatorContext ctx, String[] texts) {
            Encoding[] encodings = tokenizer.batchEncode(texts);
            NDManager manager = ctx.getNDManager();

            long[][] inputIds     = new long[encodings.length][];
            long[][] attentionMasks = new long[encodings.length][];
            long[][] tokenTypeIds  = new long[encodings.length][];

            for (int i = 0; i < encodings.length; i++) {
                inputIds[i]      = encodings[i].getIds();
                attentionMasks[i] = encodings[i].getAttentionMask();
                tokenTypeIds[i]  = encodings[i].getTypeIds();
            }

            NDArray inputIdsArr      = manager.create(inputIds);
            NDArray attentionMaskArr = manager.create(attentionMasks);
            NDArray tokenTypeIdsArr  = manager.create(tokenTypeIds);

            inputIdsArr.setName("input_ids");
            attentionMaskArr.setName("attention_mask");
            tokenTypeIdsArr.setName("token_type_ids");
            ctx.setAttachment("attentionMask", attentionMaskArr);

            return new NDList(inputIdsArr, attentionMaskArr);
        }

        @Override
        public float[][] processOutput(TranslatorContext ctx, NDList list) {
            // list[0] = last_hidden_state: [batch, seq_len, 384]
            NDArray tokenEmbeddings = list.getFirst();
            NDManager manager = ctx.getNDManager();

            NDArray attentionMask = (NDArray) ctx.getAttachment("attentionMask");

            // Masked mean pooling: Padding-Tokens nicht mitteln
            // attentionMask: [batch, seq_len] → expandDims zu [batch, seq_len, 1]
            NDArray maskExpanded = attentionMask.toType(ai.djl.ndarray.types.DataType.FLOAT32, false)
                    .expandDims(2); // [batch, seq_len, 1]

            // Summe der gewichteten Token-Embeddings
            NDArray sumEmbeddings = tokenEmbeddings.mul(maskExpanded).sum(new int[]{1}); // [batch, 384]

            // Summe der Mask-Werte (Anzahl echter Tokens pro Sequenz)
            NDArray sumMask = maskExpanded.sum(new int[]{1}).maximum(1e-9f); // [batch, 1]

            // Gewichteter Durchschnitt
            NDArray pooled = sumEmbeddings.div(sumMask); // [batch, 384]

            // L2-Normalisierung
            NDArray normalized = pooled.normalize(2f, 1); // [batch, 384]

            float[] flat = normalized.toFloatArray();
            int batch = (int) normalized.getShape().get(0);
            int dims = (int) normalized.getShape().get(1);

            float[][] result = new float[batch][dims];
            for (int i = 0; i < batch; i++) {
                System.arraycopy(flat, i * dims, result[i], 0, dims);
            }
            return result;
        }

        @Override
        public Batchifier getBatchifier() {
            return null; // We handle batching manually
        }
    }

    private static class DjlProgressAdapter implements Progress {

        private long max = 90 * 1000 * 1000;

        private final Consumer<Float> onProgress; // 0.0 – 1.0

        public DjlProgressAdapter(Consumer<Float> onProgress) {
            this.onProgress = onProgress;
        }

        @Override
        public void reset(String taskName, long max, String message) {

        }

        @Override
        public void start(long initialProgress) {

        }

        @Override
        public void end() {
            onProgress.accept(1.0f);
        }

        @Override
        public void increment(long increment) {
            if (increment == -1) end();
            if (max + increment > max) max += increment;
            onProgress.accept(Math.min(1.0f, (float) increment / max));
        }

        @Override
        public void update(long progress, String message) {

        }
    }
}