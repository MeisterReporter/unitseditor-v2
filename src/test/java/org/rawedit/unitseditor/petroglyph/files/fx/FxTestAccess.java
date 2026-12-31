package org.rawedit.unitseditor.petroglyph.files.fx;

/**
 * Lets tests of other packages ask for things that are not public.
 */
public final class FxTestAccess {

    private FxTestAccess() {
    }

    public static boolean hasCompiler() {
        return HlslCompiler.isAvailable();
    }
}
