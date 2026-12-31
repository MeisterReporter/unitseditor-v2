package org.rawedit.unitseditor.references;

import org.rawedit.unitseditor.data.IdentifierIndex.Kind;

/**
 * What a value can name.
 */
public enum RefKind {
    OBJECT("object", Kind.OBJECT),
    HARDPOINT("hardpoint", Kind.HARDPOINT),
    FACTION("faction", Kind.FACTION),
    ABILITY("ability", Kind.ABILITY),
    SFX("sfx", Kind.SFX),
    SPEECH("speech", Kind.SPEECH),
    MUSIC("music", Kind.MUSIC),
    MOVIE("movie", Kind.MOVIE),
    SURFACE_FX("surfacefx", Kind.SURFACE_FX),
    LIGHTNING("lightning", Kind.LIGHTNING),
    BLOB_MATERIAL("blob", Kind.BLOB_MATERIAL),
    TARGETING_PRIORITIES("priorities", Kind.TARGETING_PRIORITIES),
    TRADE_ROUTE("traderoute", Kind.TRADE_ROUTE),
    DECAL("decal", Kind.DECAL),
    TRACK("track", Kind.TRACK),
    /** A key of the localization files. */
    TEXT("text", null),
    /** An icon of the command bar's atlas or a file in Art/Textures. */
    TEXTURE("texture", null),
    MODEL("model", null),
    SCRIPT("script", null);

    private final String id;
    private final Kind indexKind;

    RefKind(String id, Kind indexKind) {
        this.id = id;
        this.indexKind = indexKind;
    }

    /** The name in the documentation's data and the key of the label. */
    public String id() {
        return id;
    }

    /** The kind in the index of names, or null for texts and files. */
    Kind indexKind() {
        return indexKind;
    }

    static RefKind of(String id) {
        for (RefKind kind : values()) if (kind.id.equals(id)) return kind;
        return null;
    }
}
