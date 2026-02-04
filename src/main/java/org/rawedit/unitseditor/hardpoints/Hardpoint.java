package org.rawedit.unitseditor.hardpoints;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.EaWBoolean;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.global.UnitCategory;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.interfaces.Problems;
import org.rawedit.unitseditor.interfaces.TagContainer;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

public class Hardpoint implements TagContainer, Problems {

    public static final int EMPTY = Globals.EMPTY;

    private static final Logger log = Logger.getClientInstance();

    private final ArrayList<DisplayableProblem> problems;
    private final HashMap<String, Object> properties;
    private final ProjectSettings settings;

    private long parseTime = 0;
    private String name = "";

    public Hardpoint() {
        this.problems = new ArrayList<>();
        this.properties = new HashMap<>();

        SettingsManager manager = SettingsManager.getInstance();
        this.settings = manager.getProject(ProjectSettings.class);
    }

    public void parse(Element element) {
        long startTime = System.currentTimeMillis();
        if (!element.getTagName().equalsIgnoreCase(Tags.HARDPOINT)) {
            throw new RuntimeException("Element is not a Hardpoint tag");
        }
        if (element.getAttributes().getNamedItem("Name") == null) {
            throw new RuntimeException("Hardpoint is missing 'Name' attribute");
        }
        this.name = element.getAttributes().getNamedItem("Name").getTextContent();

        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element child = (Element) node;
                String tagName = child.getTagName().toUpperCase();
                if (properties.containsKey(tagName)) {
                    // Check for duplicate tags and add them to a list of errors/warnings
                    DisplayableProblem problem = new DisplayableProblem(
                            DisplayableProblem.Type.INFO,
                            ("Duplicate tag found in '%s', the value will be overwritten. " +
                                    "Value was '%s' is now '%s'").formatted(name, properties.get(tagName).toString(),
                                    child.getTextContent()),
                            tagName);
                    addProblem(problem);
                }
                if (requiresObjectParsing(tagName)) {
                    Object result = parseToObject(tagName, child);
                    if (result != null) properties.put(tagName, result);
                } else {
                    String textContent = child.getTextContent();
                    if (!textContent.isEmpty()) {
                        Object value = parseValue(textContent);
                        properties.put(tagName, value);
                    }
                }
            }
        }

        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME));
        }
        this.parseTime = System.currentTimeMillis() - startTime;
    }

    // ------------------------
    // Custom Object Parsing --
    // ------------------------

    protected boolean requiresObjectParsing(String tagName) {
        return Arrays.asList(
                Tags.FIRE_CATEGORY_RESTRICTIONS, Tags.FIRE_INACCURACY_DISTANCE, Tags.TURRET_REST_ANGLE,
                Tags.TURRET_ROTATION_OFFSET, Tags.FIRE_PROJECTILE_TYPE
        ).contains(tagName.toUpperCase());
    }

    protected Object parseToObject(String tagName, Element root) {
        return switch (tagName.toUpperCase()) {
            case Tags.FIRE_CATEGORY_RESTRICTIONS -> parseRestrictions(root);
            case Tags.FIRE_INACCURACY_DISTANCE -> parseInaccuracy(root);
            case Tags.TURRET_REST_ANGLE,
                 Tags.TURRET_ROTATION_OFFSET -> parseRotator(root);
            case Tags.FIRE_PROJECTILE_TYPE -> parseFireProjectile(root);
            default -> null;
        };
    }

    private Rotator parseRotator(Node root) {
        try {
            String[] parts = root.getTextContent().split(",");
            float x = Float.parseFloat(parts[0].trim());
            float y = Float.parseFloat(parts[1].trim());
            float z = Float.parseFloat(parts[2].trim());
            return new Rotator(x, y, z);
        } catch (Exception e) {
            log.error("Failed to parse Rotator: " + root.getTextContent());
            return new Rotator();
        }
    }

    private ArrayList<UnitCategory> parseRestrictions(Node root) {
        ArrayList<UnitCategory> restrictions = new ArrayList<>();
        String[] categories = root.getTextContent().split(",");
        for (String category : categories) {
            String trimmed = category.trim();
            if (!trimmed.isEmpty()) {
                restrictions.add(new UnitCategory(trimmed));
            }
        }
        return restrictions;
    }

    private ArrayList<Inaccuracy> parseInaccuracy(Node root) {
        try {
            String[] parts = root.getTextContent().split(",");
            String category = parts[0].trim();
            float value = Float.parseFloat(parts[1].trim());
            Inaccuracy inaccuracy = new Inaccuracy(category, value);
            if (inaccuracy.getCategory().getCategory() != -1) {
                ArrayList<Inaccuracy> inaccuracies = getOrCreateInaccuracies();
                inaccuracies.add(inaccuracy);
                return inaccuracies;
            }
        } catch (Exception e) {
            log.error("Failed to parse inaccuracy: " + e.getMessage());
        }
        return getOrCreateInaccuracies();
    }

    @SuppressWarnings("unchecked")
    private ArrayList<Inaccuracy> getOrCreateInaccuracies() {
        Object existing = properties.get(Tags.FIRE_INACCURACY_DISTANCE);
        if (existing instanceof ArrayList) {
            return (ArrayList<Inaccuracy>) existing;
        }
        ArrayList<Inaccuracy> newList = new ArrayList<>();
        properties.put(Tags.FIRE_INACCURACY_DISTANCE, newList);
        return newList;
    }

    private Projectile parseFireProjectile(Node root) {
        String projectileName = root.getTextContent().trim();
        return Instance.getProjectileData().loadProjectileByName(projectileName, getProblems());
    }

    // ---------------------
    // Damage Calculation --
    // ---------------------

    public void recalculateDamagePerSecond(float seconds) {
        if (seconds > 0) {
            log.debug("Trying to set Damage per " + seconds + " sec with name " + name);
            Damage dmg = getFireProjectile().getDamage();
            if (dmg == null) {
                log.error("Damage is null");
                return;
            }
            Float overrideDamage = getTag(Tags.DAMAGE, Float.class);
            if (overrideDamage != null && overrideDamage >= 0) {
                dmg.setNormalizedDamage(overrideDamage);
            }
            getFireProjectile().setDamage(Damage.calculateDamagePerSeconds(dmg,
                    getMinRechargeSeconds(), getMaxRechargeSeconds(), getFireCount(), getFireDelay(), seconds));
        } else {
            log.info("With 0 seconds the damage will always be 0!");
        }
    }

    // ------------------
    // Getter & Setter --
    // ------------------

    public boolean isType(String type) {
        if (HardpointTypes.getTypes().contains(type)) {
            return HardpointTypes.getIndexOf(type) == HardpointTypes.getIndexOf(getType());
        } else {
            return false;
        }
    }

    public boolean isType(int type) {
        if (type < HardpointTypes.getTypes().size()) {
            return type == HardpointTypes.getIndexOf(getType());
        } else {
            return false;
        }
    }

    public Object getTag(String tagName) {
        return properties.get(tagName.toUpperCase());
    }

    public <T> T getTag(String tagName, Class<T> type) {
        Object value = properties.get(tagName.toUpperCase());
        if (value != null && type.isAssignableFrom(value.getClass())) {
            return type.cast(value);
        }
        return null;
    }

    @Override
    public boolean hasTag(String tagName) {
        return properties.containsKey(tagName.toUpperCase());
    }

    public void setTag(String tagName, Object value) {
        properties.put(tagName.toUpperCase(), value);
    }

    /**
     * @param tag The tag that should be returned
     *
     * @return Returns value from properties HashMap or default based on type
     */
    public Object getValueFromTag(String tag) {
        String key = tag.toUpperCase();
        if ("NAME".equals(key)) {
            return name;
        }

        Object value = properties.get(key);
        if (value == null) {
            return "";
        }
        return value;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getType() {
        return getTag(Tags.TYPE, String.class);
    }

    public void setType(String type) {
        setTag(Tags.TYPE, type);
    }

    public String getTooltipText() {
        return getTag(Tags.TOOLTIP_TEXT, String.class);
    }

    public void setTooltipText(String tooltipText) {
        setTag(Tags.TOOLTIP_TEXT, tooltipText);
    }

    public String getModelToAttach() {
        return getTag(Tags.MODEL_TO_ATTACH, String.class);
    }

    public void setModelToAttach(String modelToAttach) {
        setTag(Tags.MODEL_TO_ATTACH, modelToAttach);
    }

    public String getAttachmentBone() {
        return getTag(Tags.ATTACHMENT_BONE, String.class);
    }

    public void setAttachmentBone(String attachmentBone) {
        setTag(Tags.ATTACHMENT_BONE, attachmentBone);
    }

    public String getCollisionBone() {
        return getTag(Tags.COLLISION_MESH, String.class);
    }

    public void setCollisionBone(String collisionBone) {
        setTag(Tags.COLLISION_MESH, collisionBone);
    }

    public String getDamageBone() {
        return getTag(Tags.DAMAGE_DECAL, String.class);
    }

    public void setDamageBone(String damageBone) {
        setTag(Tags.DAMAGE_DECAL, damageBone);
    }

    public String getParticlesBone() {
        return getTag(Tags.DAMAGE_PARTICLES, String.class);
    }

    public void setParticlesBone(String particlesBone) {
        setTag(Tags.DAMAGE_PARTICLES, particlesBone);
    }

    public String getFireBoneA() {
        return getTag(Tags.FIRE_BONE_A, String.class);
    }

    public void setFireBoneA(String fireBoneA) {
        setTag(Tags.FIRE_BONE_A, fireBoneA);
    }

    public String getFireBoneB() {
        return getTag(Tags.FIRE_BONE_B, String.class);
    }

    public void setFireBoneB(String fireBoneB) {
        setTag(Tags.FIRE_BONE_B, fireBoneB);
    }

    public String getProjectile() {
        Projectile projectile = getFireProjectile();
        return projectile != null ? projectile.getName() : null;
    }

    public void setProjectile(String projectile) {
        setTag(Tags.FIRE_PROJECTILE_TYPE, Instance.getProjectileData().loadProjectileByName(projectile, getProblems()));
    }

    public String getFireSound() {
        return getTag(Tags.FIRE_SFXEVENT, String.class);
    }

    public void setFireSound(String fireSound) {
        setTag(Tags.FIRE_SFXEVENT, fireSound);
    }

    public String getTurretBone() {
        return getTag(Tags.TURRET_BONE_NAME, String.class);
    }

    public void setTurretBone(String turretBone) {
        setTag(Tags.TURRET_BONE_NAME, turretBone);
    }

    public String getBarrelBone() {
        return getTag(Tags.BARREL_BONE_NAME, String.class);
    }

    public void setBarrelBone(String barrelBone) {
        setTag(Tags.BARREL_BONE_NAME, barrelBone);
    }

    @SuppressWarnings("unchecked")
    public ArrayList<UnitCategory> getCategoryRestrictions() {
        Object value = getTag(Tags.FIRE_CATEGORY_RESTRICTIONS);
        if (value instanceof ArrayList) {
            return (ArrayList<UnitCategory>) value;
        }
        ArrayList<UnitCategory> list = new ArrayList<>();
        setTag(Tags.FIRE_CATEGORY_RESTRICTIONS, list);
        return list;
    }

    public void setCategoryRestrictions(ArrayList<UnitCategory> categoryRestrictions) {
        setTag(Tags.FIRE_CATEGORY_RESTRICTIONS, categoryRestrictions);
    }

    @SuppressWarnings("unchecked")
    public ArrayList<Inaccuracy> getFireInaccuracies() {
        Object value = getTag(Tags.FIRE_INACCURACY_DISTANCE);
        if (value instanceof ArrayList) {
            return (ArrayList<Inaccuracy>) value;
        }
        ArrayList<Inaccuracy> list = new ArrayList<>();
        setTag(Tags.FIRE_INACCURACY_DISTANCE, list);
        return list;
    }

    public void setFireInaccuracies(ArrayList<Inaccuracy> fireInaccuracies) {
        setTag(Tags.FIRE_INACCURACY_DISTANCE, fireInaccuracies);
    }

    public Rotator getRestAngle() {
        return getTag(Tags.TURRET_REST_ANGLE, Rotator.class);
    }

    public void setRestAngle(Rotator restAngle) {
        setTag(Tags.TURRET_REST_ANGLE, restAngle);
    }

    public Rotator getRotationOffset() {
        return getTag(Tags.TURRET_ROTATION_OFFSET, Rotator.class);
    }

    public void setRotationOffset(Rotator rotationOffset) {
        setTag(Tags.TURRET_ROTATION_OFFSET, rotationOffset);
    }

    public boolean isTargetable() {
        EaWBoolean value = getTag(Tags.IS_TARGETABLE, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setTargetable(boolean isTargetable) {
        EaWBoolean value = getTag(Tags.IS_TARGETABLE, EaWBoolean.class);
        value.set(isTargetable);
        setTag(Tags.IS_TARGETABLE, value);
    }

    public boolean isDestroyable() {
        EaWBoolean value = getTag(Tags.IS_DESTROYABLE, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setDestroyable(boolean isDestroyable) {
        EaWBoolean value = getTag(Tags.IS_DESTROYABLE, EaWBoolean.class);
        value.set(isDestroyable);
        setTag(Tags.IS_DESTROYABLE, value);
    }

    public boolean isTurret() {
        EaWBoolean value = getTag(Tags.IS_TURRET, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setTurret(boolean isTurret) {
        EaWBoolean value = getTag(Tags.IS_TURRET, EaWBoolean.class);
        value.set(isTurret);
        setTag(Tags.IS_TURRET, value);
    }

    public boolean isRandomizeFireBones() {
        EaWBoolean value = getTag(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setRandomizeFireBones(boolean randomizeFireBones) {
        EaWBoolean value = getTag(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, EaWBoolean.class);
        value.set(randomizeFireBones);
        setTag(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, value);
    }

    public boolean isOpportunityTargeting() {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setOpportunityTargeting(boolean opportunityTargeting) {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, EaWBoolean.class);
        value.set(opportunityTargeting);
        setTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, value);
    }

    public boolean isOpportunityIdle() {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setOpportunityIdle(boolean opportunityIdle) {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, EaWBoolean.class);
        value.set(opportunityIdle);
        setTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, value);
    }

    public float getHealth() {
        Number value = getTag(Tags.HEALTH, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setHealth(float health) {
        setTag(Tags.HEALTH, health);
    }

    public float getConeWidth() {
        Number value = getTag(Tags.FIRE_CONE_WIDTH, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setConeWidth(float coneWidth) {
        setTag(Tags.FIRE_CONE_WIDTH, coneWidth);
    }

    public float getConeHeight() {
        Number value = getTag(Tags.FIRE_CONE_HEIGHT, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setConeHeight(float coneHeight) {
        setTag(Tags.FIRE_CONE_HEIGHT, coneHeight);
    }

    public float getMinRechargeSeconds() {
        Number value = getTag(Tags.FIRE_MIN_RECHARGE_SECONDS, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setMinRechargeSeconds(float minRechargeSeconds) {
        setTag(Tags.FIRE_MIN_RECHARGE_SECONDS, minRechargeSeconds);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public float getMaxRechargeSeconds() {
        Number value = getTag(Tags.FIRE_MAX_RECHARGE_SECONDS, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setMaxRechargeSeconds(float maxRechargeSeconds) {
        setTag(Tags.FIRE_MAX_RECHARGE_SECONDS, maxRechargeSeconds);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public float getFireDelay() {
        Number value = getTag(Tags.FIRE_PULSE_DELAY_SECONDS, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public String getEngineParticlesBone() {
        return getTag(Tags.ENGINE_PARTICLES, String.class);
    }

    public void setFireDelay(float fireDelay) {
        setTag(Tags.FIRE_PULSE_DELAY_SECONDS, fireDelay);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public float getFireRange() {
        Number value = getTag(Tags.FIRE_RANGE_DISTANCE, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setFireRange(float fireRange) {
        setTag(Tags.FIRE_RANGE_DISTANCE, fireRange);
    }

    public float getRotateSpeed() {
        Number value = getTag(Tags.TURRET_ROTATE_SPEED, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setRotateSpeed(float rotateSpeed) {
        setTag(Tags.TURRET_ROTATE_SPEED, rotateSpeed);
    }

    public float getRotateExtentDegrees() {
        Number value = getTag(Tags.TURRET_ROTATE_EXTENT_DEGREES, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setRotateExtentDegrees(float rotateExtentDegrees) {
        setTag(Tags.TURRET_ROTATE_EXTENT_DEGREES, rotateExtentDegrees);
    }

    public float getElevateExtentDegrees() {
        Number value = getTag(Tags.TURRET_ELEVATE_EXTENT_DEGREES, Number.class);
        return value != null ? value.floatValue() : EMPTY;
    }

    public void setElevateExtentDegrees(float elevateExtentDegrees) {
        setTag(Tags.TURRET_ELEVATE_EXTENT_DEGREES, elevateExtentDegrees);
    }

    public int getFireCount() {
        Number value = getTag(Tags.FIRE_PULSE_COUNT, Number.class);
        return value != null ? value.intValue() : EMPTY;
    }

    public void setFireCount(int fireCount) {
        setTag(Tags.FIRE_PULSE_COUNT, fireCount);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public void setEngineParticlesBone(String engineParticlesBone) {
        setTag(Tags.ENGINE_PARTICLES, engineParticlesBone);
    }

    public void setFireProjectile(Projectile projectile) {
        if (projectile != null) {
            setTag(Tags.FIRE_PROJECTILE_TYPE, projectile);
            recalculateDamagePerSecond(settings.getFloat(ProjectSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public Projectile getFireProjectile() {
        return getTag(Tags.FIRE_PROJECTILE_TYPE, Projectile.class);
    }

    @Override
    public ArrayList<DisplayableProblem> getProblems() {
        return this.problems;
    }

    @Override
    public void addProblem(DisplayableProblem problem) {
        this.problems.add(problem);
    }

    public long getParseTime() {
        return parseTime;
    }

    @Override
    public String toString() {
        return "Hardpoint{name='%s', type='%s', propertyCount=%d}"
                .formatted(this.name, this.getType(), this.properties.size());
    }

}
