package org.rawedit.unitseditor.petroglyph.files.fx;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.files.alamo.renderer.DirectoryResourceProvider;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.StateAssignment;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Technique;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.ValueKind;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Tests the preprocessor and compares effects compiled from the published sources with the compiled ones of the game.
 */
class FxCompilerTest {

    private static String preprocess(String source, Map<String, String> files) throws FxException {
        return FxPreprocessor.process(source, "test.fx", files::get).replaceAll("\\s+", " ").strip();
    }

    @Test
    void preprocessorReplacesMacrosAndSkipsBranches() throws FxException {
        assertEquals("float a = (2 * 3); float b = 1;", preprocess("""
                #include "common.fxh"
                #if (USED) && defined(TWICE)   // comment
                float a = TWICE(3);
                #elif 1
                float wrong;
                #else
                float wrong;
                #endif
                #ifndef USED
                float wrong;
                #endif
                float b = USED; /* USED */
                """, Map.of("common.fxh", "#define USED 1\n#define TWICE(x) (2 * \\\n x)\n")));
        assertEquals("ab \"X\"", preprocess("#define X y\n#define JOIN(l, r) l ## r\nJOIN(a, b) \"X\"", Map.of()));
        assertTrue(assertThrows(FxException.class, () -> preprocess("\n#include \"no.fxh\"", Map.of())).getMessage()
                .contains("line 2"));
    }

    @Test
    void effectWithoutShadersNeedsNoCompiler() throws FxException {
        byte[] source = """
                #define SB_START StateBlock = stateblock_state {
                #define SB_END };
                float4 Diffuse : COLORIZATION < string UIName = "Diffuse"; > = {1, 0.5, 0, 1};
                static const float HALF = 0.5;
                texture BaseTexture;
                stateblock Common = stateblock_state { ZWriteEnable = false; };
                technique t0 < string LOD = "DX9"; > {
                    pass p0 {
                        StateBlock = (Common);
                        SB_START ZFunc = LESSEQUAL; TextureFactor = 0xFFFFFFFF; SB_END
                        AlphaBlendEnable = (Diffuse.w < HALF);
                        Texture[0] = (BaseTexture);
                        ColorArg1[0] = TEXTURE | COMPLEMENT;
                    }
                }
                """.getBytes(StandardCharsets.ISO_8859_1);
        FxEffect effect = FxCompiler.compile(new DirectoryResourceProvider(), "data/art/shaders/test.fx", source);
        assertEquals("COLORIZATION", effect.findParameter("Diffuse").semantic);
        assertEquals(0.5f, Float.intBitsToFloat(effect.findParameter("Diffuse").value[1]));
        List<StateAssignment> states = effect.getTechniques().getFirst().passes.getFirst().states;
        assertEquals(List.of(FxState.ZWRITE_ENABLE, FxState.ZFUNC, FxState.TEXTURE_FACTOR, FxState.ALPHA_BLEND_ENABLE,
                FxState.TEXTURE, FxState.COLOR_ARG1), states.stream().map(state -> state.state).toList());
        assertEquals(4, states.get(1).words[0]);
        assertEquals(-1, states.get(2).words[0]);
        assertEquals(ValueKind.SOURCE_EXPRESSION, states.get(3).kind);
        assertEquals("BaseTexture", states.get(4).parameter);
        assertEquals(0x12, states.get(5).words[0]);
    }

    @Test
    void numbersDoNotDependOnTheLocale() throws FxException {
        assertEquals("05e-1f*v.x+15e2+5e-1+1e0f+a[1].x+m._11.x-2e-3", HlslCompiler.withoutDecimalPoints(
                "0.5f*v.x+1.5e3+.5+1.f+a[1].x+m._11.x-2e-3"));
        assumeTrue(HlslCompiler.isAvailable(), "no HLSL compiler");
        byte[] code = HlslCompiler.compile("float4 main(float4 v : POSITION) : POSITION { return v * 0.375f; }", "main",
                "vs_2_0");
        IntBuffer words = ByteBuffer.wrap(code).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        boolean found = false;
        while (words.hasRemaining()) {
            found |= words.get() == Float.floatToRawIntBits(0.375f);
        }
        assertTrue(found, "0.375 is not in the shader");
    }

    @Test
    void sourcesEqualCompiledEffects() throws Exception {
        assumeTrue(HlslCompiler.isAvailable(), "no HLSL compiler");
        List<Path> games = GameData.roots();
        List<Path> sources = Stream.of("Base", "FoC").map(GameData::sources).toList();
        assumeFalse(games.size() < 2 || !sources.stream().allMatch(Files::isDirectory), "no published sources");

        List<String> differences = new ArrayList<>();
        int compared = 0;
        int programs = 0;
        int failed = 0;
        for (int i = 0; i < 2; i++) {
            ResourceProvider provider = new DirectoryResourceProvider(sources.get(i).toFile());
            GameData game = GameData.open(games.get(i));
            List<String> files;
            try (Stream<Path> walk = Files.walk(sources.get(i).resolve("Art/Shaders"))) {
                files = walk.map(sources.get(i)::relativize).map(path -> "data/" + path.toString().replace('\\', '/'))
                        .map(path -> path.toLowerCase()).filter(path -> path.endsWith(".fx")).sorted().toList();
            }
            for (String file : files) {
                String name = i + "/" + file.substring(FxEffectLoader.SHADER_FOLDER.length());
                FxEffect effect;
                try {
                    effect = FxCompiler.compile(provider, file, provider.read(file));
                    // This one only declares the shared parameters
                    if (!file.endsWith("alamoengine.fx")) {
                        FxProgram.build(effect, name, FxProgram.LOD_DX9, true);
                        programs++;
                    }
                } catch (FxException e) {
                    failed++;
                    differences.add(name + " FAILED: " + e.getMessage());
                    continue;
                }
                byte[] compiled = game.read(file + "o");
                if (compiled != null) {
                    compared++;
                    compare(name, effect, FxEffect.parse(compiled, file + "o"), differences);
                }
            }
        }
        System.out.println("FX sources: " + compared + " compared, " + programs + " programs, " + failed + " failed, "
                + differences.size() + " differences");
        differences.forEach(System.out::println);
        assertTrue(compared > 0);
        assertEquals(0, differences.size());
    }

    private static void compare(String name, FxEffect source, FxEffect compiled, List<String> differences) {
        for (Parameter expected : compiled.getParameters()) {
            Parameter parameter = source.findParameter(expected.name);
            if (parameter == null || parameter.type != expected.type
                    || !parameter.semantic.equals(expected.semantic) || parameter.elements != expected.elements) {
                differences.add(name + ": parameter " + expected.name);
            } else if (expected.type.isNumeric() && expected.value != null && parameter.value != null
                    && !sameWords(expected.value, parameter.value)) {
                differences.add(name + ": value of " + expected.name + " " + Arrays.toString(parameter.value) + " instead of "
                        + Arrays.toString(expected.value));
            } else if (expected.samplerStates.size() != parameter.samplerStates.size()) {
                differences.add(name + ": sampler " + expected.name);
            } else if (!expected.samplerStates.isEmpty()) {
                compareStates(name + "/" + expected.name, parameter.samplerStates.getFirst(),
                        expected.samplerStates.getFirst(), differences);
            }
        }
        if (source.getTechniques().size() != compiled.getTechniques().size()) {
            differences.add(name + ": number of techniques");
            return;
        }
        for (int t = 0; t < compiled.getTechniques().size(); t++) {
            Technique expected = compiled.getTechniques().get(t);
            Technique technique = source.getTechniques().get(t);
            if (!technique.name.equals(expected.name) || technique.passes.size() != expected.passes.size()
                    || !source.getStringAnnotation(technique.annotations, "LOD")
                    .equals(compiled.getStringAnnotation(expected.annotations, "LOD"))) {
                differences.add(name + ": technique " + expected.name);
                continue;
            }
            for (int p = 0; p < expected.passes.size(); p++) {
                compareStates(name + "/" + technique.name + "/" + p, technique.passes.get(p).states,
                        expected.passes.get(p).states, differences);
            }
        }
    }

    /** The compiler of the time did not round the last bit of floats. */
    private static boolean sameWords(int[] first, int[] second) {
        boolean same = first.length == second.length;
        for (int i = 0; same && i < first.length; i++) {
            same = Math.abs((long) first[i] - second[i]) <= 1;
        }
        return same;
    }

    private static void compareStates(String name, List<StateAssignment> states, List<StateAssignment> expected,
                                      List<String> differences) {
        if (states.size() != expected.size()) {
            differences.add(name + ": " + states.size() + " instead of " + expected.size() + " states");
            return;
        }
        for (int i = 0; i < states.size(); i++) {
            StateAssignment state = states.get(i);
            StateAssignment other = expected.get(i);
            boolean shader = state.state == FxState.VERTEX_SHADER || state.state == FxState.PIXEL_SHADER;
            // fxc counts the states of samplers from 256
            boolean same = state.state == other.state && state.index == (other.index & 0xFF);
            if (same && !shader && state.kind == ValueKind.CONSTANT && other.kind == ValueKind.CONSTANT) {
                same = sameWords(state.words, other.words);
            }
            // fxc turns a parameter of another type into an expression
            if (same && state.kind == ValueKind.PARAMETER && other.kind == ValueKind.PARAMETER) {
                same = state.parameter.equals(other.parameter);
            }
            if (!same) {
                differences.add("%s: %s[%d] %s %s instead of %s[%d] %s %s".formatted(name, FxState.name(state.state),
                        state.index, state.kind, Arrays.toString(state.words), FxState.name(other.state), other.index,
                        other.kind, Arrays.toString(other.words)));
            }
        }
    }
}
