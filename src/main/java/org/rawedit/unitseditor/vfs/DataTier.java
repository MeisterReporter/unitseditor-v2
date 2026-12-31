package org.rawedit.unitseditor.vfs;

import java.io.File;

/**
 * One layer of game data. Tiers are ordered: a file of a later tier replaces the same file of an earlier one.
 *
 * @param name name for the user, e.g. {@code Empire at War} or the folder name of a mod
 * @param kind what the tier is
 * @param data the {@code Data} folder
 */
public record DataTier(String name, Kind kind, File data) {

    public enum Kind {
        /** The base game. */
        EAW,
        /** The add-on Forces of Corruption, on top of the base game. */
        FOC,
        /** A mod the opened project builds upon. */
        BASE_MOD,
        /** The opened project, the only tier that is ever written. */
        PROJECT
    }

    public boolean editable() {
        return kind == Kind.PROJECT;
    }
}
