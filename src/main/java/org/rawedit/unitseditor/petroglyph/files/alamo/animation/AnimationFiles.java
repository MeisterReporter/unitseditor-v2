package org.rawedit.unitseditor.petroglyph.files.alamo.animation;

import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Finds the animations of a model and the model of an animation. An animation lies next to its model and is called
 * {@code <MODEL>_<TYPE>_<NN>.ALA}, for example RV_NEBULONB_D_DIE_00.ALA for RV_NEBULONB_D.ALO.
 */
public final class AnimationFiles {

    public static final String MODEL_PATH = "Data/Art/Models/";

    /**
     * The types that occur in the original games. Archives cannot be listed, so these are tried one after the other.
     */
    private static final List<String> TYPES = List.of(
            "IDLE", "DIE", "MOVE", "ATTACK", "ATTACKIDLE", "CINEMATIC", "FW_DIE", "BUILD", "TRANSITION", "WALKMOVE",
            "LAND", "TALK", "FL_DIE", "FLY", "TURNL", "TURNR", "TRANS", "DEPLOY", "UNDEPLOY", "CROUCHIDLE",
            "CELEBRATE", "BLOCK_BLASTER", "TAKEOFF", "REDIRECT_BLASTER", "ATTACKFLINCHL", "FLINCHF", "FLINCHL",
            "FLINCHR", "ATTACKFLINCHR", "CROUCHTURNR", "TALKGESTURE", "CRUSHED", "CROUCHTURNL", "CROUCHMOVE",
            "ATTACKFLINCHF", "TURNR_QUARTER", "TURNL_QUARTER", "TURNL_BEGIN", "TURNR_BEGIN", "TURNL_END",
            "TURNR_END", "TURNR_HALF", "TURNL_HALF", "EATEN_DIE", "HOLD", "OPEN", "MOVE_ENDONE", "CLOSE",
            "MOVESTART", "FLINCHB", "MOVE_ENDTHREE", "FB_ATTACK", "ATTACKFLINCHB", "MOVE_ENDTWO", "FB_RELEASE",
            "BOMBTOSS", "FB_HOLD", "SELL", "DEMOLITION", "ATTENTION", "FLYIDLE", "WARNING", "FLAME_ATTACK",
            "FLYLANDDROP", "DODGE_RIGHT", "FLYLAND", "FLYLANDIDLE", "DODGE_LEFT", "JUMP", "TEST", "PAD_BUILD",
            "PAD_SELL", "FIRE_MOVE", "FTK_RELEASE", "POUND_ATTACK", "FW_ATTACK", "IDLE_BLOCKBLASTER", "SHIELD_OFF",
            "FIRE_DIE", "FTK_HOLD", "FTK_ATTACK", "FL_ATTACK", "CHOKEDEATH", "SHIELD_ON", "WALK", "SPINMOVE",
            "DISABLED", "FTK_DIE", "ATTACHFLINCHF", "HC_DRAW", "DANCE", "ROPELAND", "HC_LOSE", "ROPESLIDE",
            "POWER_ROTATION", "EAT_ATTACK", "HC_WIN", "RUN", "IDLE_OFF", "FLAME_LOOP", "CONTAIMINATE_LOOP",
            "CONTAMINATE_ATTACK", "CONTAMINATE_RELEASE", "FLAME_END", "CONTAMINATE", "ROPE_DROP", "POWERDOWN",
            "DEATH", "RUNNING_CHARGE", "REPAIRING", "CA_DIE", "SELF_DESTRUCT", "MOVE_ENDFOUR", "IDLE_LEGLIFT",
            "ROPE_LIFT", "ALARM", "DEPLOYED_POWERUP", "HEAL", "FORCE_RUN", "DEPLOYED_DIE", "IDLE_LEGDROP",
            "DEPLOYED_CA_DIE", "ROTATE", "POWERUP", "TROOPDROP", "POWEROFF", "CHOKE", "FORCE_HEALING", "HACKING",
            "COOLDOWN", "FLYING", "SWORD_CONTROL", "SMASHBOT", "ARMED", "BOMB_TRANSITION", "DROPENING",
            "FORCE_QUAKE", "DROPEN", "SWORD_THROW", "IDLE_FULL", "IDLE_EMPTY", "FORCE_REVEAL_BEGIN", "SWORDSPIN",
            "DRCLOSED", "SWORD_CATCH", "FL_HOLD", "RECOIL", "DRCLOSING", "TURN_RIGHT", "TURN_LEFT",
            "CIN_TOUCHPANEL", "LANDING", "JETPACK", "TESTGUN", "GIRDER_DOWN", "FORCE_REVEAL_END", "GIRDER_RISE",
            "WINGUP", "WINGDOWN", "FORCE_REVEAL_LOOP", "FL_RELEASE", "KRAYT_BLAST", "LOOP", "CONTROL", "THROW",
            "CATCH", "RELEASE", "LIFT", "DROP"
    );

    /**
     * An animation that belongs to a model.
     *
     * @param label type and number, e.g. "DIE_00"
     * @param file  the file on disk, or null if it only exists in an archive
     * @param path  resource path, if there is no file
     */
    public record Entry(String label, File file, String path) {

        @Override
        public String toString() {
            return label;
        }
    }

    private AnimationFiles() {
    }

    /**
     * Finds the animations of a model. Files next to the model come before those of the game.
     *
     * @param modelFile the model
     * @param resources the files of the game, or null
     */
    public static List<Entry> findAnimations(File modelFile, ResourceProvider resources) {
        String model = withoutExtension(modelFile.getName());
        TreeMap<String, Entry> result = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        if (resources != null) {
            for (String type : TYPES) {
                for (int i = 0; i < 10; i++) {
                    String label = "%s_%02d".formatted(type, i);
                    String path = MODEL_PATH + model + "_" + label + ".ALA";
                    if (resources.exists(path)) result.put(label, new Entry(label, null, path));
                }
            }
        }

        File[] files = modelFile.getAbsoluteFile().getParentFile().listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName().toLowerCase(Locale.ROOT);
                if (!name.endsWith(".ala") || !name.startsWith(model.toLowerCase(Locale.ROOT) + "_")) continue;
                // Types have underscores as well, so only the other models tell where the name of this one ends
                String owner = longestModelOf(name, files);
                if (owner != null && !withoutExtension(owner).equalsIgnoreCase(model)) continue;
                String label = withoutExtension(file.getName()).substring(model.length() + 1);
                result.put(label, new Entry(label, file, null));
            }
        }
        return new ArrayList<>(result.values());
    }

    /**
     * Finds the model next to an animation.
     *
     * @return the file, or null
     */
    public static File findModelFile(File animationFile) {
        File[] files = animationFile.getAbsoluteFile().getParentFile().listFiles();
        if (files == null) return null;
        String owner = longestModelOf(animationFile.getName(), files);
        return owner != null ? new File(animationFile.getAbsoluteFile().getParentFile(), owner) : null;
    }

    /**
     * Finds the model an animation belongs to by its name. The longest name wins: RV_X_D_DIE_00 belongs to RV_X_D and
     * not to RV_X.
     */
    private static String longestModelOf(String animation, File[] files) {
        String name = animation.toLowerCase(Locale.ROOT);
        String longest = null;
        for (File file : files) {
            String candidate = file.getName().toLowerCase(Locale.ROOT);
            if (candidate.endsWith(".alo") && name.startsWith(withoutExtension(candidate) + "_")
                    && (longest == null || candidate.length() > longest.length())) {
                longest = file.getName();
            }
        }
        return longest;
    }

    /**
     * Finds the model of an animation in the files of the game.
     *
     * @return the resource path, or null
     */
    public static String findModelPath(File animationFile, ResourceProvider resources) {
        String name = withoutExtension(animationFile.getName());
        for (int end = name.lastIndexOf('_'); end > 0; end = name.lastIndexOf('_', end - 1)) {
            String path = MODEL_PATH + name.substring(0, end) + ".ALO";
            if (resources.exists(path)) return path;
        }
        return null;
    }

    private static String withoutExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
