package org.rawedit.unitseditor.components.editors.unit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.unit.UnitSummary.Values;
import org.rawedit.unitseditor.data.GameType;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.settings.UnitEditorSettings;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnitSummaryTest {

    private static final Values UNIT = values("tactical_health", "700");

    @TempDir
    File mod;
    private Project before;

    /** The settings belong to a mod. */
    @BeforeEach
    void open() {
        before = Instance.project;
        Instance.project = new Project(mod.getPath(), "Test", GameType.FoC);
    }

    @AfterEach
    void close() {
        Instance.project = before;
    }

    private static Values values(String... tags) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i < tags.length; i += 2) map.put(tags[i], tags[i + 1]);
        return new Values(map);
    }

    private static Values weapon(String... more) {
        Values weapon = values("type", "HARD_POINT_WEAPON_LASER", "fire_projectile_type", "Proj", "health", "200",
                "is_targetable", "Yes", "is_destroyable", "Yes", "fire_pulse_count", "4", "fire_pulse_delay_seconds",
                "0.5", "fire_min_recharge_seconds", "3", "fire_max_recharge_seconds", "4");
        for (int i = 0; i < more.length; i += 2) weapon.tags().put(more[i], more[i + 1]);
        return weapon;
    }

    /** One volley takes 1.5 s and the recharge 3.5 s, so there are twelve in a minute. */
    private static UnitSummary of(Values projectile, Values... hardpoints) {
        UnitEditorSettings settings = new UnitEditorSettings();
        settings.set(UnitEditorSettings.KEY_CALC_SHOOT_TIME, 60);
        return UnitSummary.of(UNIT, List.of(hardpoints), 0, name -> projectile, settings);
    }

    @Test
    void damageOfAllVolleysInTheTime() {
        UnitSummary summary = of(values("projectile_damage", "10"), weapon(), weapon());
        assertEquals(2 * 12 * 4 * 10, summary.hull(), 0.01);
        assertEquals(400, summary.health(), 0.01);
        assertEquals(2, summary.weapons());
    }

    @Test
    void projectileWithoutTheTagsHurtsHullAndShieldOnly() {
        UnitSummary summary = of(values("projectile_damage", "10"), weapon());
        assertEquals(480, summary.shield(), 0.01);
        assertEquals(0, summary.energy(), 0.01);
        summary = of(values("projectile_damage", "10", "projectile_does_hitpoint_damage", "No"), weapon());
        assertEquals(0, summary.hull(), 0.01);
    }

    @Test
    void hardpointReplacesTheDamage() {
        assertEquals(960, of(values("projectile_damage", "10"), weapon("projectile_damage", "20")).hull(), 0.01);
    }

    @Test
    void weaponReplacesTheTypeOfTheDamage() {
        UnitSummary summary = of(values("projectile_damage", "10", "damage_type", "Damage_A"),
                weapon("damage_type", "Damage_B"));
        assertEquals(480, summary.hull(), 0.01);
    }

    private static UnitSummary unit(double seconds, Map<String, Values> projectiles, String... tags) {
        UnitEditorSettings settings = new UnitEditorSettings();
        settings.set(UnitEditorSettings.KEY_CALC_SHOOT_TIME, seconds);
        return UnitSummary.of(values(tags), List.of(), 0, projectiles::get, settings);
    }

    /** One volley takes 0.5 s, the recharge 1.5 s and up to a third of a second more. */
    @Test
    void unitsWithoutHardpointsFireByThemselves() {
        Map<String, Values> projectiles = Map.of("Laser", values("projectile_damage", "10"),
                "Ion", values("projectile_damage", "30", "projectile_does_hitpoint_damage", "No"));
        String[] fighter = {"tactical_health", "50", "spacebehavior", "SELECTABLE, WEAPON, FIGHTER_LOCOMOTOR",
                "projectile_types", "Laser", "projectile_fire_pulse_count", "2", "projectile_fire_pulse_delay_seconds",
                "0.5", "projectile_fire_recharge_seconds", "1.5"};
        UnitSummary summary = unit(65, projectiles, fighter);
        assertEquals(30 * 2 * 10, summary.hull(), 0.01);
        assertEquals(50, summary.health(), 0.01);
        assertEquals(0, summary.hardpoints());
        assertTrue(summary.ownWeapon());

        // Its own damage counts instead, but not if it is 0
        fighter = java.util.Arrays.copyOf(fighter, 14);
        fighter[12] = "projectile_damage";
        fighter[13] = "20";
        assertEquals(30 * 2 * 20, unit(65, projectiles, fighter).hull(), 0.01);
        fighter[13] = "0.0";
        assertEquals(30 * 2 * 10, unit(65, projectiles, fighter).hull(), 0.01);

        // Every shot is one of the projectiles
        fighter[5] = "Laser, Ion";
        summary = unit(65, projectiles, fighter);
        assertEquals(300, summary.hull(), 0.01);
        assertEquals(300 + 900, summary.shield(), 0.01);
    }

    /** Wrecks inherit the projectiles, but nothing that fires them. */
    @Test
    void unitsWithoutTheBehaviourDoNotFire() {
        Map<String, Values> projectiles = Map.of("Laser", values("projectile_damage", "10"));
        UnitSummary summary = unit(60, projectiles, "projectile_types", "Laser", "behavior", "SELECTABLE",
                "landbehavior", "HIDE_WHEN_FOGGED, SPECIAL_WEAPON");
        assertFalse(summary.ownWeapon());
        assertEquals(0, summary.hull(), 0.01);
        assertTrue(unit(60, projectiles, "projectile_types", "Laser").ownWeapon());
    }

    @Test
    void onlyDestroyableHardpointsCountForTheHealth() {
        Values projectile = values("projectile_damage", "10");
        assertEquals(200, of(projectile, weapon(), weapon("is_destroyable", "No")).health(), 0.01);
        assertEquals(700, of(projectile, weapon("is_targetable", "No")).health(), 0.01);
    }
}
