package org.rawedit.unitseditor.hardpoints;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.EaWBoolean;
import org.rawedit.unitseditor.error.ProblemStackTrace;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.error.problems.MissingBonesProblem;
import org.rawedit.unitseditor.error.problems.ModelDoesNotExistProblem;
import org.rawedit.unitseditor.error.problems.ProjectileNotFoundProblem;
import org.rawedit.unitseditor.error.problems.WrongAlamoFormatProblem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.interfaces.Problems;
import org.rawedit.unitseditor.interfaces.TagContainer;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.unit.Unit;
import org.rawedit.unitseditor.unit.UnitCategory;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class Hardpoint implements TagContainer, Problems {

    public static final int EMPTY = Globals.EMPTY;
    public static final String PHASE_PARSE = "parse";
    public static final String PHASE_VALIDATION = "validation";
    public static final List<String> TAG_DUPLICATE_EXCEPTIONS = List.of(
            Tags.FIRE_INACCURACY_DISTANCE
    );
    public static final List<String> WEAPON_ONLY_TAGS = List.of(
            Tags.FIRE_BONE_A, Tags.FIRE_BONE_B, Tags.FIRE_CONE_WIDTH, Tags.FIRE_CONE_HEIGHT,
            Tags.RANDOMIZE_BETWEEN_FIRE_BONES,
            Tags.FIRE_PROJECTILE_TYPE, Tags.FIRE_MIN_RECHARGE_SECONDS, Tags.FIRE_MAX_RECHARGE_SECONDS,
            Tags.FIRE_PULSE_COUNT, Tags.FIRE_PULSE_DELAY_SECONDS, Tags.FIRE_RANGE_DISTANCE,
            Tags.FIRE_SFXEVENT, Tags.FIRE_CATEGORY_RESTRICTIONS, Tags.FIRE_INACCURACY_DISTANCE,
            Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING,
            Tags.IS_TURRET, Tags.TURRET_REST_ANGLE, Tags.TURRET_ROTATION_OFFSET, Tags.TURRET_ROTATE_SPEED,
            Tags.TURRET_ROTATE_EXTENT_DEGREES, Tags.TURRET_ELEVATE_EXTENT_DEGREES,
            Tags.TURRET_BONE_NAME, Tags.BARREL_BONE_NAME
    );

    private static final Logger log = Logger.getClientInstance();

    private final ArrayList<DisplayableProblem> problems;
    private final HashMap<String, Object> properties;
    public final ArrayList<String> changes;
    private final ArrayList<Consumer<Boolean>> changedCallbacks;
    private final UnitEditorSettings settings;

    private final Unit parent;
    private long parseTime = 0;
    private String importName = "";
    private String name = "";

    private String phase = "";

    public Hardpoint(Unit parent, String name) {
        this(parent);
        this.name = name;
        this.importName = null;
    }

    public Hardpoint(Unit parent) {
        this.parent = parent;
        this.problems = new ArrayList<>();
        this.properties = new HashMap<>();
        this.changes = new ArrayList<>();
        this.changedCallbacks = new ArrayList<>();

        SettingsManager manager = SettingsManager.getInstance();
        this.settings = manager.getProject(UnitEditorSettings.class);

        this.importName = null;
    }

    // ------------
    // Exporting --
    // ------------

    public void updateFile(File file, BiConsumer<Long, Long> callback) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setIgnoringComments(false);
            factory.setIgnoringElementContentWhitespace(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(file);

            boolean updated = false;
            Element root = doc.getDocumentElement();
            NodeList hardpoints = root.getChildNodes();
            // Update existing hardpoint element
            for (int i = 0; i < hardpoints.getLength(); i++) {
                // Find element node
                Node node = hardpoints.item(i);
                if (node.getNodeType() != Node.ELEMENT_NODE) continue;

                // Find correct unit by Name attribute
                Element hardpointElement = (Element) node;
                if (!hardpointElement.hasAttribute("Name")) continue;
                String hardpointName = hardpointElement.getAttribute("Name");
                if (!hardpointName.equals(this.importName)) continue;

                // Did the name change?
                if (!this.importName.equals(name)) {
                    hardpointElement.setAttribute("Name", name);
                }

                // Update the found element
                updateHardpointElement(hardpointElement, callback);

                updated = true;
                break;
            }
            // If the Hardpoint does not yet exist in the file, add a new element
            if (!updated) {
                Element hardpointElement = doc.createElement(StringUtil.formatTagSnakeCase(Tags.HARDPOINT));
                hardpointElement.setAttribute("Name", name);
                hardpointElement.appendChild(doc.createTextNode("\n"));
                root.appendChild(doc.createTextNode("\t"));
                root.appendChild(hardpointElement);
                root.appendChild(doc.createTextNode("\n"));
                updateHardpointElement(hardpointElement, callback);
                hardpointElement.appendChild(doc.createTextNode("\t"));

                updated = true;
            }

            if (updated) {
                exportDocument(file, doc);
            }

            clearChanges();
            notifyListeners(false);
        } catch (Exception e) {
            log.error("Failed to update file: " + file.getAbsolutePath());
            log.error(e);
        }
    }

    private void updateHardpointElement(Element hardpointElement, BiConsumer<Long, Long> callback) {
        Document doc = hardpointElement.getOwnerDocument();
        for (int x = 0; x < changes.size(); x++) {
            // When exporting consider, that some tags are specific for weapon hardpoints, skip them when
            // exporting non-weapon systems.
            if (getType() != null && HardpointTypes.isNoWeapon(getType())
                    && WEAPON_ONLY_TAGS.contains(changes.get(x).toUpperCase())) {
                continue;
            }
            // Export changes to the element
            String changedTag = changes.get(x);
            Object value = properties.get(changedTag);
            if (value == null) continue;

            Element tagElement = null;
            ArrayList<Element> tagElements = new ArrayList<>();
            NodeList children = hardpointElement.getChildNodes();

            for (int j = 0; j < children.getLength(); j++) {
                Node child = children.item(j);
                if (child.getNodeType() == Node.ELEMENT_NODE &&
                        child.getNodeName().equalsIgnoreCase(changedTag)) {
                    if (tagElement == null) tagElement = (Element) child;
                    tagElements.add((Element) child);
                }
            }

            String actualTagName = tagElement != null ? tagElement.getNodeName() :
                    StringUtil.formatTagSnakeCase(changedTag);

            if (tagElement == null) {
                tagElement = doc.createElement(actualTagName);
                hardpointElement.appendChild(doc.createTextNode("\t\t"));
                hardpointElement.appendChild(tagElement);
                hardpointElement.appendChild(doc.createTextNode("\n"));
                tagElements.add(tagElement);
            }

            while (tagElement.hasChildNodes()) {
                tagElement.removeChild(tagElement.getFirstChild());
            }

            if (requiresObjectParsing(changedTag)) {
                exportObject(tagElements, value);
            } else {
                exportValue(tagElement, value);
            }
            // Progress Update Callback
            if (callback != null) callback.accept(x + 1L, (long) changes.size());
        }
    }

    // ----------
    // Parsing --
    // ----------

    public void parse(Element element) {
        long startTime = System.currentTimeMillis();
        clearParsingProblems();
        this.phase = PHASE_PARSE;
        if (!element.getTagName().equalsIgnoreCase(Tags.HARDPOINT)) {
            throw new RuntimeException("Element is not a Hardpoint tag");
        }
        if (element.getAttributes().getNamedItem("Name") == null) {
            throw new RuntimeException("Hardpoint is missing 'Name' attribute");
        }
        this.name = importName = element.getAttributes().getNamedItem("Name").getTextContent();

        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE) {
                Element child = (Element) node;
                String tagName = child.getTagName().toUpperCase();
                if (properties.containsKey(tagName) && !TAG_DUPLICATE_EXCEPTIONS.contains(tagName.toUpperCase())) {
                    // Check for duplicate tags and add them to a list of errors/warnings
                    DisplayableProblem problem = new DisplayableProblem(
                            DisplayableProblem.Type.INFO,
                            ("Duplicate tag '%s' found in '%s', the value will be overwritten. " +
                                    "Value was '%s' is now '%s'").formatted(tagName, name,
                                    properties.get(tagName).toString(), child.getTextContent()),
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
            recalculateDamagePerSecond(settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME));
        }
        this.parseTime = System.currentTimeMillis() - startTime;
    }

    public final void validate(Consumer<Boolean> doneCallback) {
        new Thread(() -> {
            validateInt();
            if (doneCallback != null) doneCallback.accept(!problems.isEmpty());
        }).start();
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
            double x = Float.parseFloat(parts[0].trim());
            double y = Float.parseFloat(parts[1].trim());
            double z = Float.parseFloat(parts[2].trim());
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
            double value = Float.parseFloat(parts[1].trim());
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

    protected void exportObject(List<Element> elements, Object value) {
        Element first = elements.getFirst();
        switch (first.getTagName().toUpperCase()) {
            case Tags.FIRE_CATEGORY_RESTRICTIONS -> {
                @SuppressWarnings("unchecked")
                List<UnitCategory> categories = (List<UnitCategory>) value;
                first.appendChild(first.getOwnerDocument().createTextNode(
                        String.join(", ", categories.stream().map(Object::toString).toList())
                ));
            }
            case Tags.FIRE_INACCURACY_DISTANCE -> {
                @SuppressWarnings("unchecked")
                List<Inaccuracy> inaccuracies = (List<Inaccuracy>) value;
                // Fill or remove elements
                int difference = inaccuracies.size() - elements.size();
                Element parent = (Element) first.getParentNode();
                for (int i = 0; i < Math.abs(difference); i++) {
                    if (difference > 0) {
                        Element element = first.getOwnerDocument().createElement(
                                StringUtil.formatTagSnakeCase(Tags.FIRE_INACCURACY_DISTANCE)
                        );
                        parent.appendChild(element);
                        elements.add(element);
                    } else if (difference < 0) {
                        Element element = elements.removeLast();
                        parent.removeChild(element);
                    }
                }
                // Update elements
                for (int i = 0; i < inaccuracies.size(); i++) {
                    Element element = elements.get(i);
                    Inaccuracy inaccuracy = inaccuracies.get(i);
                    element.appendChild(element.getOwnerDocument().createTextNode(
                            "%s, %f".formatted(inaccuracy.getCategory(), inaccuracy.getInaccuracy())
                    ));
                }
            }
            case Tags.TURRET_REST_ANGLE,
                 Tags.TURRET_ROTATION_OFFSET -> {
                Rotator rotator = (Rotator) value;
                first.appendChild(first.getOwnerDocument().createTextNode(
                        rotator.toString()
                ));
            }
            case Tags.FIRE_PROJECTILE_TYPE -> {
                Projectile projectile = (Projectile) value;
                first.appendChild(first.getOwnerDocument().createTextNode(
                        projectile != null ? projectile.getName() : getProjectile()
                ));
            }
        }
    }

    // ---------------------
    // Damage Calculation --
    // ---------------------

    public void recalculateDamagePerSecond(double seconds) {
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

    private void checkTagChanged(String tagName, Object value) {
        // Remove tag from changes first to avoid duplicates
        boolean wasTagChanged = this.changes.remove(tagName);
        // Check if the tag exists in properties and if the value is different
        if (this.properties.containsKey(tagName)
                && (wasTagChanged || !equalObjects(this.properties.get(tagName), value))) {
            this.changes.add(tagName);
            notifyListeners(true);
        }
    }

    private void notifyListeners(boolean v) {
        for (Consumer<Boolean> callback : changedCallbacks) {
            callback.accept(v);
        }
    }

    // -------------
    // Validation --
    // -------------

    protected void validateInt() {
        clearValidationProblems();
        this.phase = PHASE_VALIDATION;
        // Check if Model_To_Attach exists and is a valid model
        boolean validAttachmentModel = false;
        String modelToAttach = getModelToAttach();
        if (modelToAttach != null && !modelToAttach.isEmpty()) {
            File modelFile = FileUtil.findSubFile(Instance.project.data(),
                    "Art/Models/%s".formatted(modelToAttach).split("/"));
            if (modelFile.exists() && modelFile.isFile()) {
                // Exists
                try {
                    String header = AlamoParser.getHeader(modelFile);
                    if (List.of(AlamoParser.SKELETON, AlamoParser.MESH, AlamoParser.LIGHTS,
                            AlamoParser.OBJECTS_AND_PROXIES).contains(header)) {
                        validAttachmentModel = true;
                    } else {
                        addProblem(new WrongAlamoFormatProblem(modelToAttach, "Particle", "Model"));
                    }
                } catch (IOException e) {
                    log.error(e);
                }
            } else {
                addProblem(new ModelDoesNotExistProblem("Hardpoint %s".formatted(getName()), modelToAttach));
            }
        }
        // Check if Attachment_Bone exists in the model
        if (getParent() != null) {
            AlamoObjectFile alo = getParent().getModel();
            if (alo != null && alo.getBones().stream()
                    .noneMatch(b -> b.getName().equalsIgnoreCase(getAttachmentBone()))) {
                addProblem(new MissingBonesProblem(getParent().getModelPath(), getAttachmentBone()));
            }
        }
        // Check if Collision_Mesh exists in the model
        if (getParent() != null && getCollisionBone() != null && !getCollisionBone().isEmpty()) {
            AlamoObjectFile alo = getParent().getModel();
            if (alo != null && alo.getBones().stream()
                    .noneMatch(b -> b.getName().equalsIgnoreCase(getCollisionBone()))) {
                addProblem(new MissingBonesProblem(getParent().getModelPath(), getCollisionBone()));
            }
        }
        // Check if Damage_Decal exists in the model
        if (getParent() != null && getDamageBone() != null && !getDamageBone().isEmpty()) {
            AlamoObjectFile alo = getParent().getModel();
            if (alo != null && alo.getBones().stream()
                    .noneMatch(b -> b.getName().equalsIgnoreCase(getDamageBone()))) {
                addProblem(new MissingBonesProblem(getParent().getModelPath(), getDamageBone()));
            }
        }
        // Check if Damage_Particles exists in the model
        if (getParent() != null && getParticlesBone() != null && !getParticlesBone().isEmpty()) {
            AlamoObjectFile alo = getParent().getModel();
            if (alo != null && alo.getBones().stream()
                    .noneMatch(b -> b.getName().equalsIgnoreCase(getParticlesBone()))) {
                addProblem(new MissingBonesProblem(getParent().getModelPath(), getParticlesBone()));
            }
        }
        // Check for Fire_Bones
        if (validAttachmentModel) {
            AlamoObjectFile alo = null;
            if (isTurret()) {
                // If it's a turret we need to check the fire bones in the attached model, not the parent model
                AlamoParser parser = new AlamoParser();
                try {
                    alo = parser.parseModel(new FileInputStream(FileUtil.findSubFile(Instance.project.data(),
                            "Art/Models/%s".formatted(modelToAttach).split("/"))));
                } catch (FileNotFoundException e) {
                    log.error(e);
                }
            } else if (getParent() != null) {
                alo = getParent().getModel();
            }
            // Check if Fire_Bone_A exists in the model
            if (alo != null && getFireBoneA() != null && !getFireBoneA().isEmpty()
                    && alo.getBones().stream().noneMatch(b -> b.getName().equalsIgnoreCase(getFireBoneA()))) {
                addProblem(new MissingBonesProblem(getParent().getModelPath(), getFireBoneA()));
            }
            // Check if Fire_Bone_B exists in the model
            if (alo != null && getFireBoneB() != null && !getFireBoneB().isEmpty()
                    && alo.getBones().stream().noneMatch(b -> b.getName().equalsIgnoreCase(getFireBoneB()))) {
                addProblem(new MissingBonesProblem(getParent().getModelPath(), getFireBoneB()));
            }
        }
        // Check if Fire_Projectile_Type exists as projectile
        if (getProjectile() != null && !getProjectile().isEmpty()) {
            List<File> lookup = Instance.lookupProjectileIdentifier(getProjectile());
            if (lookup.isEmpty()) {
                addProblem(new ProjectileNotFoundProblem(getName(), getProjectile()));
            } else if (getFireProjectile() == null) {
                addProblem(new DisplayableProblem(DisplayableProblem.Type.INFO,
                        ("Fire Projectile for Hardpoint '%s' is null, this indicates it was not correctly parsed. " +
                                "Damage statistics are not correct.").formatted(getName())));
            }
        }
        // TODO: Check if Fire_SFXEvent exists and is a valid sound event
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
        if (value == null) {
            log.warning("Null values wont be stored! Tag: " + tagName);
            return;
        }
        Object before = this.properties.get(tagName.toUpperCase());
        this.properties.put(tagName.toUpperCase(), value);
        // Check if the current value is different from the previous value.
        checkTagChanged(tagName.toUpperCase(), before);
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
        notifyListeners(true);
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

    public void setFireInaccuracies(List<Inaccuracy> fireInaccuracies) {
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
        if (value == null) value = new EaWBoolean(false, EaWBoolean.Variant.YES_NO);
        value.set(isTargetable);
        setTag(Tags.IS_TARGETABLE, value);
    }

    public boolean isDestroyable() {
        EaWBoolean value = getTag(Tags.IS_DESTROYABLE, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setDestroyable(boolean isDestroyable) {
        EaWBoolean value = getTag(Tags.IS_DESTROYABLE, EaWBoolean.class);
        if (value == null) value = new EaWBoolean(false, EaWBoolean.Variant.YES_NO);
        value.set(isDestroyable);
        setTag(Tags.IS_DESTROYABLE, value);
    }

    public boolean isTurret() {
        EaWBoolean value = getTag(Tags.IS_TURRET, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setTurret(boolean isTurret) {
        EaWBoolean value = getTag(Tags.IS_TURRET, EaWBoolean.class);
        if (value == null) value = new EaWBoolean(false, EaWBoolean.Variant.YES_NO);
        value.set(isTurret);
        setTag(Tags.IS_TURRET, value);
    }

    public boolean isRandomizeFireBones() {
        EaWBoolean value = getTag(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setRandomizeFireBones(boolean randomizeFireBones) {
        EaWBoolean value = getTag(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, EaWBoolean.class);
        if (value == null) value = new EaWBoolean(false, EaWBoolean.Variant.YES_NO);
        value.set(randomizeFireBones);
        setTag(Tags.RANDOMIZE_BETWEEN_FIRE_BONES, value);
    }

    public boolean isOpportunityTargeting() {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setOpportunityTargeting(boolean opportunityTargeting) {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, EaWBoolean.class);
        if (value == null) value = new EaWBoolean(false, EaWBoolean.Variant.TRUE_FALSE);
        value.set(opportunityTargeting);
        setTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_TARGETING, value);
    }

    public boolean isOpportunityIdle() {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, EaWBoolean.class);
        return value != null && value.get();
    }

    public void setOpportunityIdle(boolean opportunityIdle) {
        EaWBoolean value = getTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, EaWBoolean.class);
        if (value == null) value = new EaWBoolean(false, EaWBoolean.Variant.TRUE_FALSE);
        value.set(opportunityIdle);
        setTag(Tags.ALLOW_OPPORTUNITY_FIRE_WHEN_IDLE, value);
    }

    public double getHealth() {
        Number value = getTag(Tags.HEALTH, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setHealth(double health) {
        setTag(Tags.HEALTH, health);
    }

    public double getConeWidth() {
        Number value = getTag(Tags.FIRE_CONE_WIDTH, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setConeWidth(double coneWidth) {
        setTag(Tags.FIRE_CONE_WIDTH, coneWidth);
    }

    public double getConeHeight() {
        Number value = getTag(Tags.FIRE_CONE_HEIGHT, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setConeHeight(double coneHeight) {
        setTag(Tags.FIRE_CONE_HEIGHT, coneHeight);
    }

    public double getMinRechargeSeconds() {
        Number value = getTag(Tags.FIRE_MIN_RECHARGE_SECONDS, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setMinRechargeSeconds(double minRechargeSeconds) {
        setTag(Tags.FIRE_MIN_RECHARGE_SECONDS, minRechargeSeconds);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public double getMaxRechargeSeconds() {
        Number value = getTag(Tags.FIRE_MAX_RECHARGE_SECONDS, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setMaxRechargeSeconds(double maxRechargeSeconds) {
        setTag(Tags.FIRE_MAX_RECHARGE_SECONDS, maxRechargeSeconds);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public double getFireDelay() {
        Number value = getTag(Tags.FIRE_PULSE_DELAY_SECONDS, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public String getEngineParticlesBone() {
        return getTag(Tags.ENGINE_PARTICLES, String.class);
    }

    public void setFireDelay(double fireDelay) {
        setTag(Tags.FIRE_PULSE_DELAY_SECONDS, fireDelay);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public double getFireRange() {
        Number value = getTag(Tags.FIRE_RANGE_DISTANCE, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setFireRange(double fireRange) {
        setTag(Tags.FIRE_RANGE_DISTANCE, fireRange);
    }

    public double getRotateSpeed() {
        Number value = getTag(Tags.TURRET_ROTATE_SPEED, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setRotateSpeed(double rotateSpeed) {
        setTag(Tags.TURRET_ROTATE_SPEED, rotateSpeed);
    }

    public double getRotateExtentDegrees() {
        Number value = getTag(Tags.TURRET_ROTATE_EXTENT_DEGREES, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setRotateExtentDegrees(double rotateExtentDegrees) {
        setTag(Tags.TURRET_ROTATE_EXTENT_DEGREES, rotateExtentDegrees);
    }

    public double getElevateExtentDegrees() {
        Number value = getTag(Tags.TURRET_ELEVATE_EXTENT_DEGREES, Number.class);
        return value != null ? value.doubleValue() : EMPTY;
    }

    public void setElevateExtentDegrees(double elevateExtentDegrees) {
        setTag(Tags.TURRET_ELEVATE_EXTENT_DEGREES, elevateExtentDegrees);
    }

    public int getFireCount() {
        Number value = getTag(Tags.FIRE_PULSE_COUNT, Number.class);
        return value != null ? value.intValue() : EMPTY;
    }

    public void setFireCount(int fireCount) {
        setTag(Tags.FIRE_PULSE_COUNT, fireCount);
        if (getFireProjectile() != null) {
            recalculateDamagePerSecond(settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME));
        }
    }

    public void setEngineParticlesBone(String engineParticlesBone) {
        setTag(Tags.ENGINE_PARTICLES, engineParticlesBone);
    }

    public void setFireProjectile(Projectile projectile) {
        if (projectile != null) {
            setTag(Tags.FIRE_PROJECTILE_TYPE, projectile);
            recalculateDamagePerSecond(settings.getFloat(UnitEditorSettings.KEY_CALC_SHOOT_TIME));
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
        problem.setPhase(phase);
        problem.setCause(ProblemStackTrace.create());
        this.problems.add(problem);
    }

    public long getParseTime() {
        return parseTime;
    }

    public Unit getParent() {
        return parent;
    }

    public boolean hasChanges() {
        return !changes.isEmpty() || !this.name.equals(importName);
    }

    public List<String> getChanges() {
        ArrayList<String> result = new ArrayList<>(changes);
        // Special cases for type and name changes, as they are not stored in the changes list but tracked separately
        if (!name.equals(importName)) result.add(">Name<");
        return result;
    }

    public void clearChanges() {
        this.changedCallbacks.clear();
        this.changes.clear();
        this.importName = this.name;
    }

    public void addChangedCallback(Consumer<Boolean> callback) {
        this.changedCallbacks.add(callback);
    }

    private void clearParsingProblems() {
        problems.removeAll(problems.stream().filter(p -> p.getPhase().equals(PHASE_PARSE)).toList());
    }

    private void clearValidationProblems() {
        problems.removeAll(problems.stream().filter(p -> p.getPhase().equals(PHASE_VALIDATION)).toList());
    }

    public String getImportName() {
        return importName;
    }

    @Override
    public String toString() {
        return "Hardpoint{name='%s', type='%s', propertyCount=%d}"
                .formatted(this.name, this.getType(), this.properties.size());
    }

}
