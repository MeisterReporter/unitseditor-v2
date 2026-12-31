package org.rawedit.unitseditor.components.editors;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect;
import org.rawedit.unitseditor.petroglyph.files.fx.GameData;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class CompiledShaderViewerTest {

    @Test
    void everyEffectIsDescribed() throws Exception {
        assumeFalse(GameData.roots().isEmpty(), "no game data");
        GameData data = GameData.openAll();
        for (String path : data.list(".fxo")) {
            String text = CompiledShaderViewer.describe(FxEffect.parse(data.read(path), path));
            assertTrue(text.contains("technique "), path);
            assertFalse(text.contains("null"), path);
        }
    }
}
