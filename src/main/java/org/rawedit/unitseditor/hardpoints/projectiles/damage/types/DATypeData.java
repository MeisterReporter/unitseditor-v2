package org.rawedit.unitseditor.hardpoints.projectiles.damage.types;

import java.util.List;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Tags;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.ArrayList;
import java.util.Collections;

@SuppressWarnings({"unused"})
public class DATypeData {

    private static final Logger log = Logger.getClientInstance();

    private static ArrayList<DTAMod> mods = new ArrayList<>();
    private static ArrayList<String> damage = new ArrayList<>();
    private static ArrayList<String> armor = new ArrayList<>();

    private final Document gameConstants;

    public DATypeData(Document doc) {
        this.gameConstants = doc;
        loadDamageTypes();
        loadArmorTypes();
        loadDAMods();
    }

    public void loadDamageTypes() {
        Node root = gameConstants.getFirstChild();
        NodeList constants = root.getChildNodes();
        for (int i = 0; i < constants.getLength(); i++) {
            Node constant = constants.item(i);
            if (constant.getNodeName().equalsIgnoreCase(Tags.DAMAGE_TYPES)) {
                String[] damageTypes = constant.getTextContent().replaceAll("\\s+", "").split(",");
                Collections.addAll(damage, damageTypes);
            }
        }
    }

    public void loadArmorTypes() {
        Node root = gameConstants.getFirstChild();
        NodeList constants = root.getChildNodes();
        for (int i = 0; i < constants.getLength(); i++) {
            Node constant = constants.item(i);
            if (constant.getNodeName().equalsIgnoreCase(Tags.ARMOR_TYPES)) {
                String[] armorTypes = constant.getTextContent().replaceAll("\\s+", "").split(",");
                Collections.addAll(armor, armorTypes);
            }
        }
    }

    public void loadDAMods() {
        Node root = gameConstants.getFirstChild();
        NodeList constants = root.getChildNodes();
        for (int i = 0; i < constants.getLength(); i++) {
            Node constant = constants.item(i);
            if (constant.getNodeName().equalsIgnoreCase(Tags.DAMAGE_TO_ARMOR_MOD)) {
                mods.add(new DTAMod(constant.getTextContent()));
            }
        }
    }

    public static DTAMod findModByDamageAndArmor(String damage, String armor) {
        for (DTAMod mod : mods) {
            if (mod.isMod(damage, armor)) {
                return mod;
            }
        }
        log.debug("No Modifier with damage " + damage + " and armor " + armor + " found");
        return new DTAMod("Damage,Armor,1");
    }

    /** The factors of the open project. */
    public static List<DTAMod> getAllMods() {
        return List.copyOf(mods);
    }

    public ArrayList<DTAMod> getMods() {
        return mods;
    }

    public void setMods(ArrayList<DTAMod> mods) {
        DATypeData.mods = mods;
    }

    public ArrayList<String> getDamage() {
        return damage;
    }

    public void setDamage(ArrayList<String> damages) {
        DATypeData.damage = damages;
    }

    public ArrayList<String> getArmor() {
        return armor;
    }

    public void setArmor(ArrayList<String> armor) {
        DATypeData.armor = armor;
    }
}
