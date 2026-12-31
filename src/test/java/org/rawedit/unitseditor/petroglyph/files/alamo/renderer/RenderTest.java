package org.rawedit.unitseditor.petroglyph.files.alamo.renderer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.renderer.GLMesh;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.fx.FxTestAccess;
import org.rawedit.unitseditor.petroglyph.files.fx.GameData;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.lwjgl.opengl.GL11.GL_NO_ERROR;
import static org.lwjgl.opengl.GL11.glGetError;

/**
 * Renders models and particle systems of the game to {@code build/render/*.png} and checks that the original effects
 * are used and that something is visible.
 */
class RenderTest {

    private static final int SIZE = 700;
    private static final Path OUTPUT = Path.of("build", "render");

    private static final double SECONDS = System.getenv("EAW_RENDER_SECONDS") == null ? 0.6
            : Double.parseDouble(System.getenv("EAW_RENDER_SECONDS"));

    private static GameData data;

    @BeforeAll
    static void open() throws Exception {
        assumeFalse(GameData.roots().isEmpty(), "no game data");
        try {
            GLContext.getInstance().init();
            GLContext.getInstance().makeCurrent();
        } catch (RuntimeException | UnsatisfiedLinkError e) {
            assumeTrue(false, "no OpenGL context: " + e.getMessage());
        }
        // The mod replaces shaders and models, so the game's own data is used unless told otherwise
        data = System.getenv("EAW_TEST_MOD") != null ? GameData.openAll() : GameData.openGame();
        RenderResources.setProvider(data);
        Files.createDirectories(OUTPUT);
    }

    @AfterAll
    static void close() {
        RenderResources.setProvider(null);
    }

    private static byte[] read(String name) {
        byte[] bytes = data.read("data/art/models/" + name + ".alo");
        assumeTrue(bytes != null, name + " does not exist");
        return bytes;
    }

    /** Saves the picture and returns the number of pixels that are not background. */
    private static int save(AlamoRenderer renderer, Framebuffer buffer, String name) throws Exception {
        buffer.bind();
        renderer.render();
        buffer.unbind();
        ByteBuffer pixels = buffer.readPixels();
        assertEquals(GL_NO_ERROR, glGetError(), name);
        BufferedImage image = new BufferedImage(buffer.getWidth(), buffer.getHeight(), BufferedImage.TYPE_INT_RGB);
        int visible = 0;
        for (int i = 0; i < buffer.getWidth() * buffer.getHeight(); i++) {
            int b = pixels.get(i * 4) & 0xFF;
            int g = pixels.get(i * 4 + 1) & 0xFF;
            int r = pixels.get(i * 4 + 2) & 0xFF;
            image.setRGB(i % buffer.getWidth(), i / buffer.getWidth(), r << 16 | g << 8 | b);
            visible += Math.abs(r - 26) + Math.abs(g - 26) + Math.abs(b - 26) > 6 ? 1 : 0;
        }
        ImageIO.write(image, "png", OUTPUT.resolve(name + ".png").toFile());
        return visible;
    }

    private static void renderModel(String name) throws Exception {
        renderModel(name, name, true, null);
    }

    private static void renderModel(String name, String output, boolean effects, String show) throws Exception {
        AlamoObjectFile model = new AlamoParser().parseModel(new ByteArrayInputStream(read(name)));
        AlamoRenderer renderer = new AlamoRenderer();
        renderer.init(SIZE, SIZE);
        Framebuffer buffer = new Framebuffer(SIZE, SIZE);
        try {
            renderer.loadModel(model, new File("."));
            renderer.setTeamColor(0.9f, 0.1f, 0.05f);
            if (show != null) {
                for (GLMesh mesh : renderer.getMeshes()) {
                    mesh.setVisible(mesh.getName().toLowerCase().contains(show));
                }
                renderer.frameModel();
            }
            renderer.finishLoading();
            renderer.update(1.3);
            int visible = save(renderer, buffer, output);
            StringBuilder text = new StringBuilder(name + ":");
            for (GLMesh mesh : renderer.getMeshes()) {
                text.append("\n   ").append(mesh.isVisible() ? "+ " : "- ").append(mesh.getName()).append(" ")
                        .append(mesh.getMaterial().getShaderName()).append(' ').append(mesh.getMaterial().getPhase())
                        .append(mesh.getMaterial().usesEffect() ? "" : " built-in");
                if (effects && mesh.isVisible() && !mesh.getMaterial().getShaderName().equalsIgnoreCase("alDefault.fx")) {
                    assertTrue(mesh.getMaterial().usesEffect(), name + "/" + mesh.getName());
                }
            }
            System.out.println(text);
            assertTrue(visible > SIZE * SIZE / 100, name + " is not visible");
        } finally {
            renderer.cleanup();
            buffer.dispose();
        }
    }

    private static void renderParticles(String name, String output, double seconds) throws Exception {
        AlamoRenderer renderer = new AlamoRenderer();
        renderer.init(SIZE, SIZE);
        Framebuffer buffer = new Framebuffer(SIZE, SIZE);
        try {
            renderer.loadParticleSystem(new AlamoParser().parseParticle(new ByteArrayInputStream(read(name))));
            renderer.finishLoading();
            for (double t = 0; t < seconds; t += 1 / 60.0) {
                renderer.update(1 / 60.0);
            }
            assertNotNull(renderer.getParticleRenderer());
            int visible = save(renderer, buffer, output);
            System.out.println(name + ": " + renderer.getParticleRenderer().getActiveParticleCount() + " particles, "
                    + renderer.getParticleRenderer().getMaterials().stream().map(m -> m.getShaderName()
                    + (m.usesEffect() ? "" : " built-in")).toList());
            assertTrue(visible > 200, name + " is not visible");
        } finally {
            renderer.cleanup();
            buffer.dispose();
        }
    }

    @Test
    void models() throws Exception {
        String names = System.getenv("EAW_RENDER_MODELS");
        for (String name : (names != null ? names : "ev_stardestroyer,rv_moncalcruiser,ei_trooper,w_planet_moncalamari01").split(",")) {
            if (!name.isBlank()) {
                renderModel(name);
            }
        }
    }

    /** Hidden meshes can be switched on, and their effects are loaded then. */
    @Test
    void shield() throws Exception {
        renderModel("rv_moncalcruiser", "rv_moncalcruiser_shield", true, "shield");
    }

    /** Without any effect everything is drawn with the built-in shaders. */
    @Test
    void builtInShaders() throws Exception {
        RenderResources.setProvider(new ResourceProvider() {
            @Override
            public byte[] read(String path) {
                return exists(path) ? data.read(path) : null;
            }

            @Override
            public boolean exists(String path) {
                return !path.toLowerCase().contains("shaders") && data.exists(path);
            }
        });
        try {
            renderModel("ev_stardestroyer", "ev_stardestroyer_builtin", false, null);
            renderModel("rv_moncalcruiser", "rv_moncalcruiser_shield_builtin", false, "shield");
            renderParticles("p_explosion_small00", "p_explosion_small00_builtin", 0.6);
        } finally {
            RenderResources.setProvider(data);
        }
    }

    /** A mod may ship only the sources of its effects. */
    @Test
    void sources() throws Exception {
        assumeTrue(FxTestAccess.hasCompiler(), "no HLSL compiler");
        File sources = GameData.sources("FoC").toFile();
        assumeTrue(sources.isDirectory(), "no published sources");
        ResourceProvider loose = new DirectoryResourceProvider(sources);
        RenderResources.setProvider(new ResourceProvider() {
            private ResourceProvider of(String path) {
                return path.toLowerCase().contains("shaders") ? loose : data;
            }

            @Override
            public byte[] read(String path) {
                return exists(path) ? of(path).read(path) : null;
            }

            @Override
            public boolean exists(String path) {
                return !path.toLowerCase().endsWith(".fxo") && of(path).exists(path);
            }
        });
        try {
            renderModel("ev_stardestroyer", "ev_stardestroyer_source", true, null);
            renderModel("ei_trooper", "ei_trooper_source", true, null);
            renderModel("rv_moncalcruiser", "rv_moncalcruiser_shield_source", true, "shield");
        } finally {
            RenderResources.setProvider(data);
        }
    }

    /**
     * Draws every file of the game once, which takes minutes: set {@code EAW_RENDER_ALL}, and {@code EAW_TEST_MOD} to
     * include the mod.
     */
    @Test
    void everything() throws Exception {
        assumeTrue(System.getenv("EAW_RENDER_ALL") != null, "EAW_RENDER_ALL is not set");
        Framebuffer buffer = new Framebuffer(128, 128);
        Map<String, Integer> builtIn = new TreeMap<>();
        List<String> failures = new ArrayList<>();
        int models = 0;
        int systems = 0;
        for (String path : data.list(".alo")) {
            byte[] bytes = data.read(path);
            AlamoRenderer renderer = new AlamoRenderer();
            renderer.init(128, 128);
            try {
                boolean particles = bytes.length > 4 && bytes[0] == 0 && bytes[1] == 9;
                if (particles) {
                    renderer.loadParticleSystem(new AlamoParser().parseParticle(new ByteArrayInputStream(bytes)));
                    systems++;
                } else {
                    AlamoObjectFile model = new AlamoParser().parseModel(new ByteArrayInputStream(bytes));
                    if (model == null) {
                        System.out.println("NO MODEL " + path);
                        continue;
                    }
                    renderer.loadModel(model, new File("."));
                    renderer.getMeshes().forEach(mesh -> mesh.setVisible(true));
                    models++;
                }
                renderer.finishLoading();
                renderer.update(0.5);
                buffer.bind();
                renderer.render();
                buffer.unbind();
                int error = glGetError();
                if (error != GL_NO_ERROR) {
                    failures.add(path + ": OpenGL error " + error);
                }
                for (GLMesh mesh : renderer.getMeshes()) {
                    if (!mesh.getMaterial().usesEffect()) {
                        builtIn.merge(mesh.getMaterial().getShaderName().toLowerCase(), 1, Integer::sum);
                    }
                }
            } catch (Exception | StackOverflowError e) {
                StackTraceElement[] trace = e.getStackTrace();
                failures.add(path + ": " + e + (trace.length > 0 ? " at " + trace[0] : ""));
            } finally {
                renderer.cleanup();
            }
        }
        buffer.dispose();
        System.out.println("RENDERED " + models + " models, " + systems + " particle systems, " + failures.size()
                + " failures, meshes with built-in shaders: " + builtIn);
        failures.forEach(failure -> System.out.println("FAILURE " + failure));
        assertTrue(failures.isEmpty(), failures.size() + " failures");
    }

    @Test
    void particles() throws Exception {
        String names = System.getenv("EAW_RENDER_PARTICLES");
        for (String name : (names != null ? names : "p_explosion_small00,pe_corvetteengines,p_explosion_huge00").split(",")) {
            if (!name.isBlank()) {
                renderParticles(name, name, SECONDS);
            }
        }
    }
}
