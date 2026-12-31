package org.rawedit.unitseditor.components.editors.unit;

import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.docs.ProjectValidator;
import org.rawedit.unitseditor.docs.TagValidator;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.unit.XmlEdits;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;

/**
 * Something that is wrong with a unit or one of its hardpoints.
 *
 * @param hardpoint whether the place is in the text of the hardpoints instead of that of the unit
 * @param offset    the place in the text
 */
public record UnitProblem(String object, String message, boolean hardpoint, int offset) {

    private static final List<String> BONES = List.of(Tags.ATTACHMENT_BONE, Tags.COLLISION_MESH, Tags.DAMAGE_DECAL,
            Tags.DAMAGE_PARTICLES, Tags.FIRE_BONE_A, Tags.FIRE_BONE_B);

    /** The tags with the name of a bone. */
    public static boolean isBone(String tag) {
        return BONES.stream().anyMatch(tag::equalsIgnoreCase);
    }

    /** Checks the tags of an object with the documentation. */
    public static List<UnitProblem> ofTags(String text, Element object, String root, boolean hardpoint, ResourceBundle docs) {
        String start = "<" + root + ">";
        int shift = object.start() - start.length();
        XmlOutline objects = XmlOutline.of(text);
        return ProjectValidator.validate(start + text.substring(object.start(), object.end()) + "</" + root + ">")
                .stream().filter(f -> f.severity() != TagValidator.Severity.INFO && !isKnown(f, objects, hardpoint))
                .map(f -> new UnitProblem(object.name(), f.message(docs), hardpoint, f.offset() + shift)).toList();
    }

    /** Whether a missing name is a new object of the same file, or is reported by {@link #ofHardpoint} already. */
    private static boolean isKnown(TagValidator.Finding finding, XmlOutline objects, boolean hardpoint) {
        if (finding.problem() != TagValidator.Problem.MISSING_REFERENCE) return false;
        return objects.object(finding.value()) != null || hardpoint && (isBone(finding.tag())
                || finding.tag().equalsIgnoreCase(Tags.MODEL_TO_ATTACH)
                || finding.tag().equalsIgnoreCase(Tags.FIRE_PROJECTILE_TYPE));
    }

    /** Checks what a hardpoint uses: bones of the models, its own model and its projectile. */
    public static List<UnitProblem> ofHardpoint(String text, Element hardpoint, String unitModel, Models models,
                                         ResourceBundle texts) {
        List<UnitProblem> result = new ArrayList<>();
        UnitSummary.Values values = UnitSummary.Values.of(text, hardpoint, Map.of());
        String ownModel = values.text(Tags.MODEL_TO_ATTACH);
        for (Element tag : hardpoint.children()) {
            String value = XmlEdits.valueOf(text, tag);
            if (value.isEmpty()) continue;
            String message = null;
            if (tag.tag().equalsIgnoreCase(Tags.MODEL_TO_ATTACH) && Instance.getResources() != null
                    && !models.exists(value)) {
                message = texts.getString("problem.model").formatted(value);
            } else if (tag.tag().equalsIgnoreCase(Tags.FIRE_PROJECTILE_TYPE)
                    && Instance.lookupProjectileIdentifier(value).isEmpty()) {
                message = texts.getString("problem.projectile").formatted(value);
            } else if (isBone(tag.tag())) {
                // All but the place where it is attached can be part of its own model as well
                boolean own = !ownModel.isEmpty() && !tag.tag().equalsIgnoreCase(Tags.ATTACHMENT_BONE);
                Set<String> names = models.names(unitModel), ownNames = own ? models.names(ownModel) : Set.of();
                if (!names.isEmpty() && !names.contains(value) && !ownNames.contains(value)) {
                    message = texts.getString("problem.bone").formatted(value,
                            own ? unitModel + " / " + ownModel : unitModel);
                }
            }
            if (message != null) result.add(new UnitProblem(hardpoint.name(), message, true, tag.start()));
        }
        return result;
    }
}
