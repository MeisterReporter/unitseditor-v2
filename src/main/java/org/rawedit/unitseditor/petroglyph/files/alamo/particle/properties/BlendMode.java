package org.rawedit.unitseditor.petroglyph.files.alamo.particle.properties;

import static org.lwjgl.opengl.GL11.*;

public enum BlendMode {

    NONE,
    NORMAL,
    ADDITIVE,
    TRANSPARENT,
    INVERSE;

    public static BlendMode ofIndex(int index) {
        return switch (index) {
            case 0 -> NONE;
            case 1, 4 -> ADDITIVE;
            case 2, 5 -> TRANSPARENT;
            case 3, 6 -> INVERSE;
            default -> NORMAL;
        };
    }

    public void applyOpenGL() {
        switch (this) {
            case NONE -> {
                glDisable(GL_BLEND);
            }
            case NORMAL -> {
                glEnable(GL_BLEND);
                glBlendFunc(GL_ONE, GL_ONE);
            }
            case ADDITIVE -> {
                glEnable(GL_BLEND);
                glBlendFunc(GL_SRC_ALPHA, GL_ONE);
            }
            case TRANSPARENT -> {
                glEnable(GL_BLEND);
                glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            }
            case INVERSE -> {
                glEnable(GL_BLEND);
                glBlendFunc(GL_ONE_MINUS_DST_COLOR, GL_ZERO);
            }
        }
    }

}
