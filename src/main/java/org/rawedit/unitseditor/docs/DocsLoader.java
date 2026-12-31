package org.rawedit.unitseditor.docs;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.BufferedInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Reads the documentation resources written by tools/docs/generate_docs.py. They are read as streams, because the
 * resources of a packaged build are inside a JAR.
 */
final class DocsLoader {

    private static final String FOLDER = "/org/rawedit/unitseditor/docs/";

    record Data(List<TagContext> contexts, List<EnumDefinition> enums, List<DocEntry> tags, List<DocEntry> lua,
                List<DocEntry> files) {
    }

    private interface ElementReader<T> {
        T read(JsonReader in) throws IOException;
    }

    private DocsLoader() {
    }

    static Data load() {
        // The tags are by far the largest file, so the calling thread takes them and the pool everything else.
        CompletableFuture<List<DocEntry>> lua = async(() -> read("lua-api.json", in -> entry(in, DocKind.FUNCTION)));
        CompletableFuture<List<DocEntry>> files = async(() -> read("files.json", in -> entry(in, DocKind.FILE)));
        CompletableFuture<List<EnumDefinition>> enums = async(() -> read("enums.json", DocsLoader::enumDefinition));
        CompletableFuture<List<TagContext>> contexts = async(() -> read("contexts.json", DocsLoader::context));
        List<DocEntry> tags = read("xml-tags.json", in -> entry(in, DocKind.TAG));
        return new Data(contexts.join(), enums.join(), tags, lua.join(), files.join());
    }

    private static <T> CompletableFuture<T> async(Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(supplier);
    }

    private static <T> List<T> read(String name, ElementReader<T> reader) {
        try (InputStream stream = DocsLoader.class.getResourceAsStream(FOLDER + name)) {
            if (stream == null) throw new FileNotFoundException("Missing resource " + FOLDER + name);
            try (JsonReader in = new JsonReader(
                    new InputStreamReader(new BufferedInputStream(stream, 1 << 16), StandardCharsets.UTF_8))) {
                List<T> result = new ArrayList<>();
                in.beginArray();
                while (in.hasNext()) result.add(reader.read(in));
                in.endArray();
                return result;
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static DocEntry entry(JsonReader in, DocKind defaultKind) throws IOException {
        DocEntry e = new DocEntry();
        e.kind = defaultKind;
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "name" -> e.name = in.nextString();
                case "owner" -> e.owner = in.nextString();
                case "group" -> e.group = in.nextString().intern();
                case "contexts" -> e.contexts = usages(in);
                case "main" -> e.mainContext = in.nextString().intern();
                case "type" -> e.type = in.nextString().intern();
                case "kind" -> {
                    String kind = in.nextString();
                    if (defaultKind == DocKind.TAG) e.valueKind = ValueKind.parse(kind);
                    else e.kind = DocKind.valueOf(kind.toUpperCase(Locale.ROOT));
                }
                case "unit" -> e.unit = in.nextString().intern();
                case "default" -> e.defaultValue = in.nextString();
                case "min" -> e.min = in.nextString();
                case "max" -> e.max = in.nextString();
                case "enums" -> e.enums = stringMap(in);
                case "refs" -> e.references = stringMap(in);
                case "engine" -> e.engine = in.nextString().intern();
                case "original" -> e.original = in.nextString().intern();
                case "certainty" -> e.certainty = certainty(in.nextString());
                case "ignored" -> e.ignored = in.nextBoolean();
                case "effectInEawAdvanced" -> e.effectInEawAdvanced = in.nextBoolean();
                case "noEffect" -> e.noEffect = in.nextBoolean();
                case "text" -> e.text = in.nextString();
                case "note" -> e.note = in.nextString();
                case "example" -> e.example = in.nextString();
                case "related" -> e.related = strings(in);
                case "params" -> e.parameters = parameters(in);
                case "returns" -> e.returns = in.nextString().intern();
                case "block" -> e.returnsBlock = in.nextBoolean();
                case "blocking" -> e.blocking = in.nextBoolean();
                case "debug" -> e.debugOnly = in.nextBoolean();
                case "handler" -> e.handler = in.nextBoolean();
                case "modes" -> e.modes = in.nextString();
                case "file" -> e.file = in.nextString();
                case "eawAdvanced" -> e.eawAdvanced = in.nextString().intern();
                default -> in.skipValue();
            }
        }
        in.endObject();
        return e;
    }

    private static Certainty certainty(String text) {
        return Certainty.valueOf(text.toUpperCase(Locale.ROOT));
    }

    private static Map<String, DocEntry.Usage> usages(JsonReader in) throws IOException {
        Map<String, DocEntry.Usage> result = new LinkedHashMap<>(4);
        in.beginObject();
        while (in.hasNext()) {
            String context = in.nextName().intern();
            int eaw = 0, foc = 0;
            List<String> files = List.of();
            boolean container = false;
            String min = null, max = null, example = null;
            in.beginObject();
            while (in.hasNext()) {
                switch (in.nextName()) {
                    case "eaw" -> eaw = in.nextInt();
                    case "foc" -> foc = in.nextInt();
                    case "files" -> files = strings(in);
                    case "container" -> container = in.nextBoolean();
                    case "min" -> min = in.nextString();
                    case "max" -> max = in.nextString();
                    case "example" -> example = in.nextString();
                    default -> in.skipValue();
                }
            }
            in.endObject();
            result.put(context, new DocEntry.Usage(eaw, foc, files, container, min, max, example));
        }
        in.endObject();
        return result;
    }

    private static List<DocEntry.Parameter> parameters(JsonReader in) throws IOException {
        List<DocEntry.Parameter> result = new ArrayList<>(4);
        in.beginArray();
        while (in.hasNext()) {
            String name = "", type = "any", text = "";
            boolean optional = false;
            in.beginObject();
            while (in.hasNext()) {
                switch (in.nextName()) {
                    case "name" -> name = in.nextString();
                    case "type" -> type = in.nextString().intern();
                    case "optional" -> optional = in.nextBoolean();
                    case "text" -> text = in.nextString();
                    default -> in.skipValue();
                }
            }
            in.endObject();
            result.add(new DocEntry.Parameter(name, type, optional, text));
        }
        in.endArray();
        return result;
    }

    private static EnumDefinition enumDefinition(JsonReader in) throws IOException {
        String id = "", title = "", separator = "none";
        boolean closed = false;
        List<EnumDefinition.Value> values = new ArrayList<>();
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "id" -> id = in.nextString();
                case "title" -> title = in.nextString();
                case "closed" -> closed = in.nextBoolean();
                case "separator" -> separator = in.nextString().intern();
                case "values" -> {
                    in.beginArray();
                    while (in.hasNext()) values.add(enumValue(in));
                    in.endArray();
                }
                default -> in.skipValue();
            }
        }
        in.endObject();
        return new EnumDefinition(id, title, closed, separator, values);
    }

    private static EnumDefinition.Value enumValue(JsonReader in) throws IOException {
        String name = "", text = "", modes = null, parameter = null, engine = null;
        Certainty certainty = Certainty.OBSERVED;
        boolean ignored = false;
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "name" -> name = in.nextString();
                case "text" -> text = in.nextString();
                case "modes" -> modes = in.nextString();
                case "parameter" -> parameter = in.nextString();
                case "certainty" -> certainty = certainty(in.nextString());
                case "engine" -> engine = in.nextString();
                case "ignored" -> ignored = in.nextBoolean();
                default -> in.skipValue();
            }
        }
        in.endObject();
        return new EnumDefinition.Value(name, text, modes, parameter, certainty, engine, ignored);
    }

    private static TagContext context(JsonReader in) throws IOException {
        String id = "", title = "", group = "", description = "", open = null, parent = null;
        List<String> elements = List.of(), suffixes = List.of(), roots = List.of();
        in.beginObject();
        while (in.hasNext()) {
            switch (in.nextName()) {
                case "id" -> id = in.nextString().intern();
                case "title" -> title = in.nextString();
                case "group" -> group = in.nextString();
                case "description" -> description = in.nextString();
                case "open" -> open = in.nextString();
                case "parent" -> parent = in.nextString();
                case "elements" -> elements = strings(in);
                case "suffixes" -> suffixes = strings(in);
                case "roots" -> roots = strings(in);
                default -> in.skipValue();
            }
        }
        in.endObject();
        return new TagContext(id, title, group, description, elements, suffixes, roots, open, parent);
    }

    private static List<String> strings(JsonReader in) throws IOException {
        List<String> result = new ArrayList<>(4);
        in.beginArray();
        while (in.hasNext()) {
            if (in.peek() == JsonToken.STRING) result.add(in.nextString());
            else in.skipValue();
        }
        in.endArray();
        return result;
    }

    private static Map<String, String> stringMap(JsonReader in) throws IOException {
        Map<String, String> result = new LinkedHashMap<>(4);
        in.beginObject();
        while (in.hasNext()) result.put(in.nextName().intern(), in.nextString().intern());
        in.endObject();
        return result;
    }
}
