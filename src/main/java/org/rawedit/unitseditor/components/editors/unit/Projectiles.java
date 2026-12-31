package org.rawedit.unitseditor.components.editors.unit;

import org.rawedit.unitseditor.components.editors.form.Inheritance;
import org.rawedit.unitseditor.components.editors.form.ProjectNames;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The values of projectiles, of the mod or the game, including what they inherit. They are kept until a file changes.
 */
public final class Projectiles {

    private final Map<String, Optional<UnitSummary.Values>> projectiles = new ConcurrentHashMap<>();

    public void clear() {
        projectiles.clear();
    }

    /** The values of a projectile, or null if there is none of the name. */
    public UnitSummary.Values find(String name) {
        return projectiles.computeIfAbsent(name.toLowerCase(Locale.ROOT), key -> {
            Inheritance.Source source = ProjectNames.object(name);
            return source == null ? Optional.empty() : Optional.of(UnitSummary.Values.of(source.text(), source.object(),
                    Inheritance.of(source.text(), source.object(), ProjectNames::object)));
        }).orElse(null);
    }
}
