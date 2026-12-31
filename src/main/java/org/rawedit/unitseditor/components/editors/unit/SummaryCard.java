package org.rawedit.unitseditor.components.editors.unit;

import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * The combat values of a unit side by side, in several rows if there is little room.
 */
public final class SummaryCard extends FlowPane {

    private final ResourceBundle texts;
    private final Label health;
    private final Label hardpoints;
    private final Label hull;
    private final Label shield;
    private final Label energy;
    private final Label average;
    private final Tooltip damageTip = new Tooltip();
    private final Tooltip weaponTip = new Tooltip();

    public SummaryCard(ResourceBundle texts) {
        this.texts = texts;
        getStyleClass().add("summary-card");
        setPrefWrapLength(200);
        health = value("health");
        hardpoints = value("hardpoints");
        hull = value("hull");
        shield = value("shield");
        energy = value("energy");
        average = value("average");
        Tooltip.install(hardpoints.getParent(), weaponTip);
        for (Label label : new Label[]{hull, shield, energy, average}) Tooltip.install(label.getParent(), damageTip);
    }

    private Label value(String key) {
        Label value = new Label("–");
        value.getStyleClass().add("summary-value");
        Label name = new Label(texts.getString("summary." + key));
        name.getStyleClass().add("muted");
        VBox box = new VBox(value, name);
        getChildren().add(box);
        return value;
    }

    public void show(UnitSummary summary, String armor, String shieldType) {
        health.setText(format(summary.health()));
        hardpoints.setText(format(summary.hardpoints()));
        weaponTip.setText(texts.getString("summary.weapons").formatted(summary.weapons())
                + (summary.ownWeapon() ? "\n" + texts.getString("summary.own_weapon") : ""));
        hull.setText(format(summary.hull()));
        shield.setText(format(summary.shield()));
        energy.setText(format(summary.energy()));
        average.setText(format(summary.average()));
        damageTip.setText(texts.getString("summary.tip").formatted(format(summary.seconds()), armor, shieldType));
    }

    /** Numbers are written with a point everywhere, so there is no separator that could be mistaken for one. */
    private static String format(double value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.ROOT);
        format.setGroupingUsed(false);
        format.setMaximumFractionDigits(value < 100 ? 1 : 0);
        return format.format(value);
    }
}
