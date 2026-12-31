package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.TagTopics;
import org.rawedit.unitseditor.docs.ValueKind;
import org.rawedit.unitseditor.unit.UnitType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The order in the form inside of a topic, and which tags are important enough to be offered even when they are not set.
 */
final class FormSections {

    /** What makes up a unit; tags that are not set are shown as empty fields. */
    private static final List<String> UNIT = List.of("Text_ID", "Encyclopedia_Text", "Encyclopedia_Unit_Class",
            "Affiliation", "CategoryMask", "Icon_Name", "Scale_Factor", "Tactical_Health", "Armor_Type",
            "Shield_Points", "Shield_Refresh_Rate", "Max_Speed", "Max_Rate_Of_Turn", "MovementClass", "Tech_Level",
            "Build_Cost_Credits", "Build_Time_Seconds", "Behavior", "Death_Clone", "SFXEvent_Select", "SFXEvent_Move",
            "SFXEvent_Attack", "Unit_Abilities_Data");
    private static final List<String> SPACE = List.of("Ship_Class", "Space_Model_Name", "Shield_Armor_Type",
            "Energy_Capacity", "Energy_Refresh_Rate", "HardPoints", "Space_Layer", "SpaceBehavior");
    private static final List<String> LAND = List.of("Land_Model_Name", "LandBehavior");
    private static final List<String> HARDPOINT = List.of("Type", "Tooltip_Text", "Is_Targetable", "Is_Destroyable",
            "Health", "Attachment_Bone", "Collision_Mesh", "Damage_Decal", "Damage_Particles", "Model_To_Attach");
    private static final List<String> WEAPON = List.of("Fire_Projectile_Type", "Fire_Bone_A", "Fire_Bone_B",
            "Fire_Min_Recharge_Seconds", "Fire_Max_Recharge_Seconds", "Fire_Pulse_Count", "Fire_Pulse_Delay_Seconds",
            "Fire_Range_Distance", "Fire_Cone_Width", "Fire_Cone_Height", "Fire_Inaccuracy_Distance", "Fire_SFXEvent",
            "Is_Turret");
    private static final List<String> PROJECTILE = List.of("Projectile_Category", "Damage_Type", "Projectile_Damage",
            "Projectile_Does_Hitpoint_Damage", "Projectile_Does_Shield_Damage", "Projectile_Does_Energy_Damage",
            "Projectile_Max_Flight_Distance", "Max_Speed", "Space_Model_Name", "Scale_Factor");
    private static final List<String> ABILITY = List.of("Type", "Recharge_Seconds", "Expiration_Seconds",
            "Supports_Autofire");

    private FormSections() {
    }

    /** Position in a section: the important tags in their order, then the others as in the file. */
    static int rank(String tag, List<String> important) {
        int first = TagTopics.FIRST.indexOf(tag.toLowerCase(Locale.ROOT));
        if (first >= 0) return first;
        for (int i = 0; i < important.size(); i++) {
            if (important.get(i).equalsIgnoreCase(tag)) return TagTopics.FIRST.size() + i;
        }
        return Integer.MAX_VALUE;
    }

    /**
     * The tags to show although they are not set.
     *
     * @param objectTag the tag of the object, e.g. {@code SpaceUnit}
     * @param type      the value of its {@code Type} tag, or null
     */
    static List<String> important(DocsService docs, String objectTag, String context, String type) {
        String tag = objectTag.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        if (context == null) return result;
        if (context.equals("HardPoint")) {
            result.addAll(HARDPOINT);
            if (type == null || type.toUpperCase(Locale.ROOT).contains("WEAPON")) result.addAll(WEAPON);
        } else if (tag.equals("projectile")) {
            result.addAll(PROJECTILE);
        } else if (context.equals("UnitAbility")) {
            result.addAll(ABILITY);
        } else if (context.equals("GameObject")) {
            if (tag.endsWith("company") || tag.contains("squadron")) {
                result.addAll(List.of("Text_ID", "Encyclopedia_Text", "Affiliation", "Icon_Name",
                        tag.contains("squadron") ? "Squadron_Units" : "Company_Units", "Build_Cost_Credits",
                        "Build_Time_Seconds", "Tech_Level"));
            } else if (UnitType.isType(tag) || tag.startsWith("ground") || tag.contains("unit")) {
                result.addAll(UNIT);
                boolean land = tag.startsWith("ground");
                if (!land) result.addAll(SPACE);
                if (land || !tag.startsWith("space") && !tag.equals("starbase")) result.addAll(LAND);
            } else {
                result.add("Text_ID");
            }
        } else {
            docs.tagsIn(context).stream().filter(d -> d.valueKind() != ValueKind.BLOCK && !d.isIgnored()).limit(6)
                    .forEach(d -> result.add(d.name()));
        }
        return result;
    }
}
