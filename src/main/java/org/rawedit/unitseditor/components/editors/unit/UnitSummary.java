package org.rawedit.unitseditor.components.editors.unit;

import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.components.editors.form.Inheritance;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.HardpointTypes;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * The combat values of a unit.
 *
 * @param health     health of the unit, or of all its hardpoints that can be destroyed
 * @param hardpoints number of its hardpoints
 * @param weapons    number of its hardpoints that fire
 * @param seconds    the time the damage is for
 */
public record UnitSummary(double health, int hardpoints, int weapons, double hull, double shield, double energy,
                          double average, double seconds) {

    /** The values of an object by the names of their tags in lower case. */
    public record Values(Map<String, String> tags) {

        /** The last one of several tags counts, as in the game. */
        public static Values of(String text, Element object, Map<String, Inheritance.Value> inherited) {
            Map<String, String> tags = new HashMap<>();
            inherited.forEach((tag, value) -> tags.put(tag, value.value()));
            for (Element tag : object.children()) {
                if (tag.children().isEmpty()) tags.put(tag.tag().toLowerCase(Locale.ROOT), XmlEdits.valueOf(text, tag));
            }
            return new Values(tags);
        }

        public String text(String tag) {
            return tags.getOrDefault(tag.toLowerCase(Locale.ROOT), "");
        }

        public double number(String tag, double standard) {
            try {
                // The game writes 1.5f as well
                return Double.parseDouble(text(tag));
            } catch (NumberFormatException e) {
                return standard;
            }
        }

        public boolean is(String tag) {
            return is(tag, false);
        }

        /** @param standard what the game uses for an object without the tag */
        public boolean is(String tag, boolean standard) {
            if (text(tag).isEmpty()) return standard;
            return text(tag).equalsIgnoreCase("yes") || text(tag).equalsIgnoreCase("true");
        }
    }

    /** The damage of abilities that are a weapon, e.g. a super laser. */
    public static double abilityDamage(String text, Element unit) {
        double damage = 0;
        for (Element data : unit.childrenNamed("Unit_Abilities_Data")) {
            for (Element ability : data.childrenNamed("Unit_Ability")) {
                Values values = Values.of(text, ability, Map.of());
                if (!List.of("SUPER_LASER", "ENERGY_WEAPON").contains(values.text(Tags.TYPE).toUpperCase(Locale.ROOT))) {
                    continue;
                }
                String name = values.text(Tags.GUI_ACTIVATED_ABILITY_NAME);
                for (Element abilities : unit.childrenNamed("Abilities")) {
                    for (Element weapon : abilities.children()) {
                        if (weapon.name() == null || !weapon.name().equalsIgnoreCase(name)) continue;
                        Values own = Values.of(text, weapon, Map.of());
                        damage += own.number(Tags.DAMAGE_PER_FRAME, 0) * own.number(Tags.FIRE_FRAME, 0);
                    }
                }
            }
        }
        return damage;
    }

    /**
     * Calculates the values. Takes a moment, as the projectiles are searched in the files.
     *
     * @param abilities   damage of the abilities
     * @param projectiles finds the values of a projectile or returns null
     */
    public static UnitSummary of(Values unit, List<Values> hardpoints, double abilities,
                                 Function<String, Values> projectiles, UnitEditorSettings settings) {
        double seconds = settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME);
        double hull = abilities, shield = abilities, energy = 0, health = 0;
        int weapons = 0;
        for (Values hardpoint : hardpoints) {
            if (hardpoint.is(Tags.IS_TARGETABLE) && hardpoint.is(Tags.IS_DESTROYABLE)) {
                health += Math.max(0, hardpoint.number(Tags.HEALTH, 0));
            }
            if (hardpoint.text(Tags.TYPE).isEmpty() || HardpointTypes.isNoWeapon(hardpoint.text(Tags.TYPE))) continue;
            weapons++;
            Damage damage = damage(hardpoint, seconds, projectiles, settings);
            if (damage == null) continue;
            hull += damage.getHullDamage();
            shield += damage.getShieldDamage();
            energy += damage.getEnergyDamage();
        }
        // Units without such hardpoints, e.g. fighters, have a health of their own
        if (health == 0) health = unit.number(Tags.TACTICAL_HEALTH, 0);
        boolean withEnergy = settings.getBool(UnitEditorSettings.KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE);
        double average = withEnergy ? (hull + shield + energy) / 3 : (hull + shield) / 2;
        return new UnitSummary(health, hardpoints.size(), weapons, hull, shield, energy, average, seconds);
    }

    /** What a hardpoint does in a time, or null if it does not count. */
    private static Damage damage(Values hardpoint, double seconds, Function<String, Values> projectiles,
                                 UnitEditorSettings settings) {
        String name = hardpoint.text(Tags.FIRE_PROJECTILE_TYPE);
        List<String> excluded = settings.getList(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES, String.class);
        if (name.isEmpty() || seconds <= 0 || excluded != null && excluded.stream().anyMatch(name::equalsIgnoreCase)) {
            return null;
        }
        Values projectile = projectiles.apply(name);
        if (projectile == null) return null;
        String type = projectile.text(Tags.DAMAGE_TYPE).isEmpty() ? Damage.DEFAULT_DAMAGE
                : projectile.text(Tags.DAMAGE_TYPE);
        // The hardpoint can replace the damage of the projectile
        double single = hardpoint.number(Tags.PROJECTILE_DAMAGE, projectile.number(Tags.PROJECTILE_DAMAGE,
                projectile.number(Tags.PROJECTILE_BLAST_AREA_DAMAGE, 0)));
        Damage damage = new Damage(single,
                DATypeData.findModByDamageAndArmor(type, settings.getString(UnitEditorSettings.KEY_CALC_ARMOR)),
                DATypeData.findModByDamageAndArmor(type, settings.getString(UnitEditorSettings.KEY_CALC_SHIELD)));
        damage.setDoesHPDamage(projectile.is(Tags.PROJECTILE_DOES_HITPOINT_DAMAGE, true));
        damage.setDoesShieldDamage(projectile.is(Tags.PROJECTILE_DOES_SHIELD_DAMAGE, true));
        damage.setDoesEnergyDamage(projectile.is(Tags.PROJECTILE_DOES_ENERGY_DAMAGE));

        double minimum = hardpoint.number(Tags.FIRE_MIN_RECHARGE_SECONDS, 0);
        double maximum = hardpoint.number(Tags.FIRE_MAX_RECHARGE_SECONDS, minimum);
        int count = (int) hardpoint.number(Tags.FIRE_PULSE_COUNT, 1);
        double pause = hardpoint.number(Tags.FIRE_PULSE_DELAY_SECONDS, 0);
        // Without any pause it would be an endless number of shots: count one salvo
        if (minimum + maximum <= 0 && (count - 1) * pause <= 0) minimum = maximum = seconds;
        return Damage.calculateDamagePerSeconds(damage, minimum, maximum, count, pause, seconds,
                settings.getBool(UnitEditorSettings.KEY_CALC_LEGACY));
    }
}
