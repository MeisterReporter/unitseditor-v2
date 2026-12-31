package org.rawedit.unitseditor.petroglyph.files.fx;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.GLContext;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Technique;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.lwjgl.opengl.GL33.*;

/**
 * Translates every compiled effect of the available game data and links every pass in a real OpenGL 3.3 context.
 */
class FxBulkTest {

    private GameData data;
    private int sources;
    private int effects;
    private int techniques;
    private int passes;
    private int fixedPasses;
    private final Map<String, Integer> models = new TreeMap<>();
    private final List<String> failures = new ArrayList<>();
    private final Path dump = Path.of("build", "fx-dump");

    @Test
    void everyEffectTranslatesAndLinks() throws Exception {
        List<Path> roots = GameData.roots();
        assumeFalse(roots.isEmpty(), "no game data");
        try {
            GLContext.getInstance().init();
            GLContext.getInstance().makeCurrent();
        } catch (RuntimeException | UnsatisfiedLinkError e) {
            assumeTrue(false, "no OpenGL context: " + e.getMessage());
        }

        for (int i = 0; i < roots.size(); i++) {
            GameData data = GameData.open(roots.get(i));
            this.data = data;
            for (String path : data.list(".fxo")) {
                check(data.read(path), i + "/" + path.substring(path.indexOf("shaders/") + 8));
            }
        }
        if (HlslCompiler.isAvailable()) {
            for (String game : List.of("Base", "FoC")) {
                Path root = GameData.sources(game);
                if (!Files.isDirectory(root.resolve("Art/Shaders"))) {
                    continue;
                }
                data = GameData.open(root);
                for (String path : data.list(".fx")) {
                    sources++;
                    check(data.read(path), game + "/" + path.substring(path.indexOf("shaders/") + 8));
                }
            }
            System.out.println("FX bulk: " + sources + " of the effects are sources");
        }
        System.out.printf("FX bulk: %d effects, %d techniques, %d passes (%d without shaders), %d failures%n", effects,
                techniques, passes, fixedPasses, failures.size());
        System.out.println("FX shader models: " + models);
        failures.forEach(System.out::println);
        assertTrue(effects > 0);
        assertEquals(List.of(), failures);
    }

    private void check(byte[] bytes, String name) {
        FxEffect effect;
        try {
            effect = name.endsWith(".fx") ? FxCompiler.compile(data, FxEffectLoader.SHADER_FOLDER
                    + name.substring(name.indexOf('/') + 1), bytes) : FxEffect.parse(bytes, name);
        } catch (FxException e) {
            failures.add(name + ": " + e.getMessage());
            return;
        }
        effects++;
        for (int i = 0; i < effect.getObjectCount(); i++) {
            byte[] code = effect.getObject(i);
            if (code.length >= 4 && code[3] == -1 && (code[2] == -1 || code[2] == -2)) {
                models.merge(FxShaderTranslator.modelOf(code), 1, Integer::sum);
            }
        }
        for (Technique technique : effect.getTechniques()) {
            techniques++;
            for (boolean color : new boolean[]{true, false}) {
                try {
                    List<FxProgram.PassProgram> programs = FxProgram.buildTechnique(effect, technique, color);
                    for (FxProgram.PassProgram pass : programs) {
                        if (color) {
                            passes++;
                            fixedPasses += pass.isFixedFunction() ? 1 : 0;
                        }
                        link(pass, name + "/" + technique.name + "/" + pass.getName());
                        FxParameterValues values = new FxParameterValues(effect);
                        FxPassState state = pass.evaluate(values, new FxEngineValues());
                        pass.constants(true, values, new FxEngineValues(), state);
                        pass.constants(false, values, new FxEngineValues(), state);
                    }
                } catch (Exception e) {
                    failures.add(name + "/" + technique.name + ": " + e);
                }
            }
        }
    }

    private void link(FxProgram.PassProgram pass, String name) throws Exception {
        String vertexSource = pass.getVertexSource();
        String pixelSource = pass.getPixelSource();
        Path file = dump.resolve(name.replace('/', '_') + ".glsl");
        Files.createDirectories(dump);
        Files.writeString(file, vertexSource + "\n// ---------- pixel ----------\n" + pixelSource);
        int vertex = compile(GL_VERTEX_SHADER, vertexSource, name);
        int pixel = compile(GL_FRAGMENT_SHADER, pixelSource, name);
        int program = glCreateProgram();
        glAttachShader(program, vertex);
        glAttachShader(program, pixel);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
            failures.add(name + ": link: " + glGetProgramInfoLog(program));
        }
        glDeleteShader(vertex);
        glDeleteShader(pixel);
        glDeleteProgram(program);
    }

    private int compile(int type, String source, String name) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            failures.add(name + ": compile: " + glGetShaderInfoLog(shader));
        }
        return shader;
    }
}
