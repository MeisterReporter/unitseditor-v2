package org.rawedit.unitseditor.references;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.docs.DocLinks;
import org.rawedit.unitseditor.petroglyph.files.alamo.model.file.AlamoObjectFile;
import org.rawedit.unitseditor.petroglyph.files.alamo.parse.AlamoParser;
import org.rawedit.unitseditor.petroglyph.files.mtd.MegaTextureDirectory;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureFile;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.settings.Language;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * Describes what a name stands for: the text of a key, the picture of an icon, the tags of an object. The result is
 * Markdown for a tooltip. Reads files, so it belongs on a background thread.
 */
public final class ReferenceDocs {

    private static final Logger log = Logger.getClientInstance();

    private static final int MAX_TAGS = 14;
    private static final int MAX_VALUE = 90;
    private static final int MAX_TEXT = 500;
    private static final int MAX_LANGUAGES = 4;
    private static final int MAX_IMAGE = 200;

    private static SoftReference<MegaTextureDirectory> gameAtlas = new SoftReference<>(null);
    private static ReferenceSource atlasOf;

    private final ReferenceSource source;
    private final ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs",
            Language.getLocale(), ReferenceDocs.class.getClassLoader());

    public ReferenceDocs(ReferenceSource source) {
        this.source = source;
    }

    /** The language of the interface with the name the game uses, e.g. {@code german}. */
    public static String language() {
        return Language.getLocale().getDisplayLanguage(Locale.ENGLISH).toLowerCase(Locale.ROOT);
    }

    /**
     * What a name stands for, or null when nothing of that kind and name exists.
     */
    public String describe(RefKind kind, String name) {
        if (!source.exists(kind, name)) return null;
        StringBuilder text = new StringBuilder("*").append(bundle.getString("reference." + kind.id())).append("*\n\n");
        switch (kind) {
            case TEXT -> texts(name, text);
            case TEXTURE -> texture(name, text);
            case MODEL -> model(name, text);
            case SCRIPT -> script(name, text);
            default -> object(kind, name, text);
        }
        text.append("[").append(bundle.getString("tooltip.open")).append("](").append(DocLinks.toDefinition(kind, name))
                .append(")\n");
        return text.toString();
    }

    /** Says that nothing of this kind has the name. */
    public String missing(RefKind kind) {
        return "*" + bundle.getString("reference." + kind.id()) + "*\n\n" + bundle.getString("tooltip.missing") + "\n";
    }

    private void texts(String key, StringBuilder text) {
        Map<String, String> found = source.textsOf(key);
        List<String> order = new ArrayList<>(found.keySet());
        List<String> preferred = List.of("english", language());
        order.sort((a, b) -> preferred.indexOf(b) - preferred.indexOf(a));
        for (String language : order.subList(0, Math.min(MAX_LANGUAGES, order.size()))) {
            String value = found.get(language).strip();
            text.append("**").append(Character.toUpperCase(language.charAt(0))).append(language.substring(1))
                    .append(":** ").append(value.isEmpty() ? "–" : plain(shorten(value, MAX_TEXT))).append("\n\n");
        }
    }

    // ----------
    // Objects --
    // ----------

    private void object(RefKind kind, String name, StringBuilder text) {
        IdentifierEntry entry = source.target(kind, name, null);
        // A faction can stand in a list of objects
        if (entry == null && kind == RefKind.OBJECT) entry = source.target(RefKind.FACTION, name, null);
        if (entry == null) return;
        String xml;
        try {
            xml = TextFile.read(entry.file()).text();
        } catch (IOException e) {
            log.warning("Cannot read " + entry.file() + ": " + e.getMessage());
            return;
        }
        text.append(plain(entry.file().getName())).append(entry.line() > 0 ? ":" + entry.line() : "").append("\n\n");
        XmlOutline.Element object = find(XmlOutline.of(xml).root(), name);
        if (object == null) return;
        for (XmlOutline.Element tag : object.children()) {
            if (!tag.tag().equalsIgnoreCase("Text_ID")) continue;
            Map<String, String> shown = source.textsOf(tag.value(xml));
            String value = shown.getOrDefault(language(), shown.getOrDefault("english", ""));
            if (!value.isBlank()) text.append("**").append(plain(shorten(value.strip(), MAX_VALUE))).append("**\n\n");
            break;
        }
        text.append("```xml\n<").append(object.tag()).append(" Name=\"").append(object.name()).append("\">\n");
        int shown = 0;
        for (XmlOutline.Element tag : object.children()) {
            if (shown++ == MAX_TAGS) {
                text.append("  ...\n");
                break;
            }
            text.append("  <").append(tag.tag()).append('>')
                    .append(tag.children().isEmpty() ? shorten(tag.value(xml), MAX_VALUE) : "...")
                    .append("</").append(tag.tag()).append(">\n");
        }
        text.append("</").append(object.tag()).append(">\n```\n\n");
    }

    private static XmlOutline.Element find(XmlOutline.Element parent, String name) {
        if (parent == null) return null;
        if (name.trim().equalsIgnoreCase(parent.name() == null ? "" : parent.name().trim())) return parent;
        for (XmlOutline.Element child : parent.children()) {
            XmlOutline.Element found = find(child, name);
            if (found != null) return found;
        }
        return null;
    }

    // --------
    // Files --
    // --------

    private void texture(String name, StringBuilder text) {
        BufferedImage image = null;
        String size = "";
        if (source.hasIcon(name)) {
            MegaTextureDirectory atlas = atlas();
            if (atlas != null) image = atlas.getTexture(name);
        } else {
            ResourceLocation location = source.fileOf(RefKind.TEXTURE, name);
            text.append(plain(location.fileName())).append(" · ").append(plain(location.describe())).append("\n\n");
            try {
                TextureFile file = TextureFile.read(location.read());
                image = file.image().toBufferedImage(true);
                size = " · " + file.formatName();
            } catch (IOException | RuntimeException e) {
                log.debug("No preview of " + location.path() + ": " + e.getMessage());
            }
        }
        if (image == null) return;
        text.append("![](").append(dataUri(image)).append(")\n\n").append(image.getWidth()).append(" × ")
                .append(image.getHeight()).append(size).append("\n\n");
    }

    /** The command bar's atlas of the project, or that of the game. */
    private MegaTextureDirectory atlas() {
        MegaTextureDirectory own = org.rawedit.unitseditor.Instance.getMegaTextureDirectory();
        if (own != null && own.isLoaded()) return own;
        synchronized (ReferenceDocs.class) {
            MegaTextureDirectory atlas = atlasOf == source ? gameAtlas.get() : null;
            if (atlas != null) return atlas;
            byte[] table = source.resources().read(ReferenceSource.ATLAS);
            byte[] image = source.resources().read("Data/Art/Textures/Mt_commandbar.tga");
            if (table == null || image == null) return null;
            try {
                atlas = new MegaTextureDirectory(table, image);
            } catch (IOException e) {
                log.warning("Cannot read the icons of the game: " + e.getMessage());
                return null;
            }
            gameAtlas = new SoftReference<>(atlas);
            atlasOf = source;
            return atlas;
        }
    }

    private static String dataUri(BufferedImage image) {
        double scale = Math.min(1, (double) MAX_IMAGE / Math.max(image.getWidth(), image.getHeight()));
        if (scale < 1) {
            BufferedImage small = new BufferedImage(Math.max(1, (int) (image.getWidth() * scale)),
                    Math.max(1, (int) (image.getHeight() * scale)), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = small.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(image, 0, 0, small.getWidth(), small.getHeight(), null);
            g.dispose();
            image = small;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            return "";
        }
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    private void model(String name, StringBuilder text) {
        ResourceLocation location = source.fileOf(RefKind.MODEL, name);
        text.append(plain(location.fileName())).append(" · ").append(plain(location.describe())).append("\n\n");
        try {
            byte[] data = location.read();
            if (AlamoParser.isParticleFile(data)) {
                text.append(bundle.getString("tooltip.particle")
                        .formatted(new AlamoParser().parseParticle(data).getEmitterCount())).append("\n\n");
                return;
            }
            AlamoObjectFile model = new AlamoParser().parseModel(data);
            text.append(bundle.getString("tooltip.model").formatted(model.getTriangleCount(),
                    model.getMeshChunks().size(), model.getBones().size())).append("\n\n");
        } catch (IOException | RuntimeException e) {
            log.debug("Cannot read " + location.path() + ": " + e.getMessage());
        }
    }

    private void script(String name, StringBuilder text) {
        ResourceLocation location = source.fileOf(RefKind.SCRIPT, name);
        text.append(plain(location.path())).append(" · ").append(plain(location.describe())).append("\n\n");
        try {
            byte[] data = location.read();
            if (data.length > 0 && data[0] == 0x1B) return; // The game brings its scripts compiled
            // The header of the original scripts says nothing about them
            List<String> lines = TextFile.of(data).text().lines()
                    .filter(line -> !line.isBlank() && !line.strip().startsWith("--")).limit(MAX_TAGS).toList();
            if (!lines.isEmpty()) text.append("```lua\n").append(String.join("\n", lines)).append("\n```\n\n");
        } catch (IOException e) {
            log.warning("Cannot read " + location.path() + ": " + e.getMessage());
        }
    }

    // -------
    // Text --
    // -------

    private static String shorten(String text, int length) {
        String line = text.replaceAll("\\s+", " ");
        return line.length() <= length ? line : line.substring(0, length - 3) + "...";
    }

    /** Text of a mod that must not be read as Markdown or HTML. */
    private static String plain(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replaceAll("([\\\\`*_\\[\\]#])", "\\\\$1");
    }
}
