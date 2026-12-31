package org.rawedit.unitseditor.components.editors.form;

import org.rawedit.unitseditor.docs.DocEntry;
import org.rawedit.unitseditor.docs.DocsService;
import org.rawedit.unitseditor.docs.ValueKind;
import org.rawedit.unitseditor.unit.UnitType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The order in the form: which section a tag belongs to, and which tags are important enough to be offered even when
 * they are not set.
 */
final class FormSections {

    static final String GENERAL = "general";
    static final String OTHER = "other";

    /** The sections in their order. */
    static final List<String> ORDER = List.of(GENERAL, "appearance", "combat", "weapon", "projectile", "movement",
            "build", "spawn", "abilities", "behavior", "sounds", "death", OTHER);

    /** Puts the tags whose name contains the pattern into a section. The first rule that fits decides. */
    private record Rule(String section, Pattern name) {
    }

    private static final List<Rule> RULES = new ArrayList<>();

    private static void rule(String section, String name) {
        RULES.add(new Rule(section, Pattern.compile(name)));
    }

    static {
        rule("sounds", "sfx|speech|music|^sound");
        rule("death", "^death|deathclone|death_clone|destruction|destruct|^spin_away|^debris|remove_upon_death|_on_death"
                + "|^should_death|hulk|lifetime_seconds");
        rule("abilities", "abilit|^tsw_|special_weapon|superweapon|stealth");
        rule("projectile", "^projectile_|blast|detonat");
        rule("weapon", "^fire_|^turret_|barrel_bone|muzzle|recharge|^damage_type|^damage$|inaccuracy|attack_distance"
                + "|^weapon_|_fire_|^fires_|targeting|holster");
        rule("combat", "health|shield|armor|energy|damage|collidable|combat|hardpoint|immune|squash|bounty"
                + "|property_flags|^is_targetable|^is_destroyable|victory_relevant|_attack_|chase_range|sensor");
        rule("spawn", "spawn|squadron|company_|create_team|garrison|transport|squad_|_survivor|reinforcement");
        rule("build", "build|cost|required|tech_level|credits|population|upgrade|production|maintenance|political"
                + "|timeline|base_level|starbase|star_base|bribe|piracy|capacity|score_");
        rule("movement", "speed|thrust|rate_of|acceleration|deceleration|movement|locomotor|hyperspace|space_layer"
                + "|layer_z|bank_turn|formation|lift|^occupation|obstacle|passab|hover|_turn|mass$|walk|crouch|follow"
                + "|footprint|strafe|push|collision");
        rule("appearance", "model|icon|scale|^gui_|select_box|radar|particle|blob|texture|color|bone|anim|visible"
                + "|reflection|refraction|lod_|decal|mesh|bracket|_offset|extent|bounds|fow_|detail|occlusion|surfacefx"
                + "|render|sprite|terrain|light");
        rule("behavior", "behavior|script|^ai_|priority|evaluator|influence|capture|^can_|^is_|autoresolve");
        rule(GENERAL, "text|name|affiliation|category|variant|class$|type$|hero|faction|ranking|sort_order");
    }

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

    static String of(String tag, DocEntry doc) {
        String name = tag.toLowerCase(Locale.ROOT);
        ValueKind kind = doc == null ? null : doc.valueKind();
        if (kind == ValueKind.SFX || kind == ValueKind.SPEECH || kind == ValueKind.MUSIC) return "sounds";
        if (FIRST.contains(name)) return GENERAL;
        for (Rule rule : RULES) if (rule.name.matcher(name).find()) return rule.section;
        return OTHER;
    }

    /** Tags that are first in the form, in this order. */
    private static final List<String> FIRST = List.of("text_id", "variant_of_existing_type", "type", "ship_class",
            "affiliation", "categorymask", "encyclopedia_unit_class", "encyclopedia_text", "tooltip_text");

    /** Position in a section: the important tags in their order, then the others as in the file. */
    static int rank(String tag, List<String> important) {
        int first = FIRST.indexOf(tag.toLowerCase(Locale.ROOT));
        if (first >= 0) return first;
        for (int i = 0; i < important.size(); i++) {
            if (important.get(i).equalsIgnoreCase(tag)) return FIRST.size() + i;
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
