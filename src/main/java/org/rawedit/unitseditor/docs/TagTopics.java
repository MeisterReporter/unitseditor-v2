package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The topics tags are grouped by, in the form of an object and in the handbook.
 */
public final class TagTopics {

    public static final String GENERAL = "general";
    public static final String OTHER = "other";

    /** The sections in their order. */
    public static final List<String> ORDER = List.of(GENERAL, "appearance", "combat", "weapon", "projectile", "movement",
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

    /** Tags that are first in the form, in this order. */
    public static final List<String> FIRST = List.of("text_id", "variant_of_existing_type", "type", "ship_class",
            "affiliation", "categorymask", "encyclopedia_unit_class", "encyclopedia_text", "tooltip_text");

    private TagTopics() {
    }

    public static String of(String tag, DocEntry doc) {
        String name = tag.toLowerCase(Locale.ROOT);
        ValueKind kind = doc == null ? null : doc.valueKind();
        if (kind == ValueKind.SFX || kind == ValueKind.SPEECH || kind == ValueKind.MUSIC) return "sounds";
        if (FIRST.contains(name)) return GENERAL;
        for (Rule rule : RULES) if (rule.name.matcher(name).find()) return rule.section;
        return OTHER;
    }
}
