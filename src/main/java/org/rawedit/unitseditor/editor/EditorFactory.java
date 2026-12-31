package org.rawedit.unitseditor.editor;

import org.apache.commons.io.FilenameUtils;
import org.apache.tika.Tika;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.editors.ShaderEditor;
import org.rawedit.unitseditor.components.editors.CameraPathEditor;
import org.rawedit.unitseditor.components.editors.MoviePlayer;
import org.rawedit.unitseditor.components.editors.ArchiveEditor;
import org.rawedit.unitseditor.components.editors.AudioEditor;
import org.rawedit.unitseditor.components.editors.TextureEditor;
import org.rawedit.unitseditor.components.editors.AlamoAnimationEditor;
import org.rawedit.unitseditor.components.editors.AlamoObjectViewer;
import org.rawedit.unitseditor.components.editors.AlamoParticleEditor;
import org.rawedit.unitseditor.components.editors.CompiledShaderViewer;
import org.rawedit.unitseditor.components.editors.DATEditor;
import org.rawedit.unitseditor.components.editors.LuaEditor;
import org.rawedit.unitseditor.components.editors.MTDEditor;
import org.rawedit.unitseditor.components.editors.TextEditor;
import org.rawedit.unitseditor.components.editors.UnitEditor;
import org.rawedit.unitseditor.components.editors.form.ObjectEditor;
import org.rawedit.unitseditor.error.problems.WrongAlamoFormatProblem;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.unit.UnitParser;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;

public final class EditorFactory {

    public static final Tika tika = Instance.tika;

    private final File file;

    public EditorFactory(File file) {
        this.file = file;
    }

    /**
     * @return the editor, or null if there is none for the file
     */
    public Editor build() {
        // Known formats first: some binary ones look like text and the other way round
        Editor editor = switch (FilenameUtils.getExtension(file.getName()).toLowerCase(Locale.ROOT)) {
            case "alo" -> alamoEditor();
            case "ala" -> new AlamoAnimationEditor();
            case "mtd" -> new MTDEditor();
            case "dat" -> new DATEditor();
            case "dds", "tga", "png", "jpg", "jpeg", "bmp" -> new TextureEditor();
            case "wav", "mp3" -> new AudioEditor();
            case "bik" -> new MoviePlayer();
            case "tec" -> new CameraPathEditor();
            case "meg" -> new ArchiveEditor();
            case "fxo" -> new CompiledShaderViewer();
            case "fx", "fxh", "h", "hlsl" -> new ShaderEditor();
            default -> null;
        };
        if (editor != null || isBinary(file)) return editor;
        return switch (FilenameUtils.getExtension(file.getName()).toLowerCase(Locale.ROOT)) {
            case "xml" -> UnitParser.isUnitFile(file) ? new UnitEditor() : new ObjectEditor();
            case "lua" -> new LuaEditor();
            default -> new TextEditor();
        };
    }

    private Editor alamoEditor() {
        try {
            String header = AlamoParser.getHeader(file);
            boolean model = List.of(AlamoParser.SKELETON, AlamoParser.MESH, AlamoParser.LIGHTS,
                    AlamoParser.OBJECTS_AND_PROXIES).contains(header);
            return model ? new AlamoObjectViewer() : new AlamoParticleEditor();
        } catch (IOException e) {
            return null;
        }
    }

    private boolean isBinary(File file) {
        try {
            String type = Files.probeContentType(file.toPath());
            if (type == null) {
                String mimeType = tika.detect(file);
                return mimeType == null || !isTextMimeType(mimeType);
            } else {
                return !isTextMimeType(type);
            }
        } catch (IOException e) {
            return true;
        }
    }

    private boolean isTextMimeType(String mimeType) {
        return mimeType.startsWith("text") || mimeType.endsWith("xml")
                || mimeType.endsWith("plain");
    }
}
