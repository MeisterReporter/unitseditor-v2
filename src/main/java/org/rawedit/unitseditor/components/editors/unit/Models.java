package org.rawedit.unitseditor.components.editors.unit;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.Bone;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The bones of models, of the mod or the game. Reading a model takes a moment, so they are kept until a file changes.
 */
public final class Models {

    /** A model without bones and one that is missing are different. */
    private record Entry(boolean found, List<Bone> bones, Set<String> names) {
    }

    private final Map<String, Entry> models = new ConcurrentHashMap<>();

    public void clear() {
        models.clear();
    }

    public boolean exists(String model) {
        return load(model).found;
    }

    /** The bones of a model, empty if it cannot be read. */
    public List<Bone> bones(String model) {
        return model == null || model.isBlank() ? List.of() : load(model).bones;
    }

    /** The names of the bones and meshes of a model, without case. */
    public Set<String> names(String model) {
        return model == null || model.isBlank() ? Set.of() : load(model).names;
    }

    private Entry load(String model) {
        return models.computeIfAbsent(model.toLowerCase(Locale.ROOT), key -> {
            ResourceIndex resources = Instance.getResources();
            ResourceLocation location = resources == null ? null : resources.find("Data/Art/Models/" + model);
            if (location == null) return new Entry(false, List.of(), Set.of());
            try {
                AlamoObjectFile file = new AlamoParser().parseModel(new ByteArrayInputStream(location.read()));
                List<Bone> bones = file.getBones() == null ? List.of() : List.copyOf(file.getBones());
                Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                bones.forEach(bone -> names.add(bone.getName()));
                if (file.getMeshChunks() != null) file.getMeshChunks().forEach(mesh -> names.add(mesh.getName()));
                return new Entry(true, bones, names);
            } catch (IOException | RuntimeException e) {
                Logger.getClientInstance().error(e);
                return new Entry(true, List.of(), Set.of());
            }
        });
    }
}
