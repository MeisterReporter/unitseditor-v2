package org.rawedit.unitseditor.docs;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.references.References;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.ResourceIndex;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The {@link TagValidator} with what the open project adds: the game it is made for, and its own categories, movement
 * classes, damage types and so on.
 */
public final class ProjectValidator {

    private static final Logger log = Logger.getClientInstance();

    /** The lists of names a mod can extend, by the file that holds them as elements. */
    private static final Map<String, String> ENUM_FILES = Map.of(
            "GameObjectCategory", "GameObjectCategoryType",
            "GameObjectProperty", "GameObjectPropertiesType",
            "MovementClass", "MovementClassType",
            "WeatherCategory", "ObjectWeatherCategoryType");
    private static final Pattern ELEMENT = Pattern.compile("<(\\w+)>");

    private static ResourceIndex validatorOf;
    private static boolean validatorAdvanced;
    private static TagValidator validator;

    private ProjectValidator() {
    }

    /** Whether the mod is made for EAW Advanced, so that its tags count as known. */
    public static boolean isForEawAdvanced() {
        return Instance.project != null && SettingsManager.getInstance().getProject(ProjectSettings.class)
                .getBool(ProjectSettings.KEY_EAW_ADVANCED);
    }

    /** Checks the text of an XML file. Can be called from any thread. */
    public static List<TagValidator.Finding> validate(String xml) {
        return current().validate(xml);
    }

    /** Checks the text of a script. Can be called from any thread. */
    public static List<TagValidator.Finding> validateLua(String lua) {
        return current().validateLua(lua);
    }

    /** Forgets the names of the project, after its enumerations or settings changed. */
    public static synchronized void reset() {
        validator = null;
    }

    private static synchronized TagValidator current() {
        ResourceIndex resources = Instance.getResources();
        boolean advanced = isForEawAdvanced();
        if (validator == null || validatorOf != resources || validatorAdvanced != advanced) {
            TagValidator created = new TagValidator(advanced
                    ? TagValidator.Target.EAW_ADVANCED : TagValidator.Target.ORIGINAL);
            if (resources != null) addNames(created, resources);
            if (Instance.project != null) {
                ProjectSettings settings = SettingsManager.getInstance().getProject(ProjectSettings.class);
                created.checkSyntax(settings.getBool(ProjectSettings.KEY_CHECK_SYNTAX));
                if (settings.getBool(ProjectSettings.KEY_CHECK_REFERENCES)) created.withReferences(References::current);
            }
            validator = created;
            validatorOf = resources;
            validatorAdvanced = advanced;
        }
        return validator;
    }

    private static void addNames(TagValidator validator, ResourceIndex resources) {
        ENUM_FILES.forEach((id, file) -> {
            String text = read(resources, "Data/XML/Enum/" + file + ".xml");
            if (text == null) return;
            Set<String> names = new LinkedHashSet<>();
            Matcher matcher = ELEMENT.matcher(text.replaceAll("(?s)<!--.*?-->", ""));
            while (matcher.find()) names.add(matcher.group(1));
            if (names.size() > 1) validator.withValues(id, names);
        });
        String constants = read(resources, "Data/XML/GameConstants.xml");
        if (constants == null) return;
        addList(validator, "DamageType", constants, "Damage_Types");
        addList(validator, "ArmorType", constants, "Armor_Types");
    }

    private static void addList(TagValidator validator, String id, String xml, String tag) {
        Matcher matcher = Pattern.compile("(?is)<" + tag + ">(.*?)</" + tag + ">").matcher(xml);
        if (!matcher.find()) return;
        List<String> names = Arrays.stream(matcher.group(1).replaceAll("(?s)<!--.*?-->", "").split("[\\s,|]+"))
                .filter(n -> !n.isBlank()).toList();
        if (!names.isEmpty()) validator.withValues(id, names);
    }

    private static String read(ResourceIndex resources, String path) {
        byte[] bytes = resources.read(path);
        if (bytes == null) log.debug("No " + path);
        return bytes == null ? null : TextFile.of(bytes).text();
    }
}
