package org.rawedit.unitseditor.petroglyph.files.fx;

import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Parameter;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Pass;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Shape;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.StateAssignment;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Technique;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.Type;
import org.rawedit.unitseditor.petroglyph.files.fx.FxEffect.ValueKind;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Reads the {@code fx_2_0} binary (.fxo).
 * <p>
 * All values are little-endian 32-bit words. The file has two regions: a data area with types, names and values that
 * are addressed by offset, and a sequential stream of counts, parameters, techniques, objects and "complex states"
 * (state values that are not constants). Every offset and count is checked before it is used.
 */
final class FxEffectReader {

    private static final int MAGIC = 0xFEFF0901;
    /** First word of a preshader blob. */
    static final int PRESHADER_VERSION = 0x46580200;
    /** Technique index of a complex state that belongs to a sampler parameter. */
    private static final int NO_TECHNIQUE = 0xFFFFFFFF;

    private static final int COMPLEX_CODE = 0;
    private static final int COMPLEX_PARAMETER = 1;
    private static final int COMPLEX_ARRAY_SELECTOR = 2;

    private final ByteBuffer data;
    private final String source;

    private int dataSize;
    private int position;

    private byte[][] objects;
    private final List<Parameter> parameters = new ArrayList<>();
    private final List<Technique> techniques = new ArrayList<>();

    FxEffectReader(byte[] data, String source) {
        this.data = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        this.source = source;
    }

    FxEffect read() throws FxException {
        if (data.capacity() < 8 || word(0) != MAGIC) {
            throw fail("not an fx_2_0 effect");
        }
        dataSize = word(4);
        if (dataSize < 0 || 8L + dataSize > data.capacity()) {
            throw fail("the data area is larger than the file");
        }
        position = 8 + dataSize;

        int parameterCount = next();
        int techniqueCount = next();
        next(); // Shader count, not needed
        int objectCount = next();
        if (objectCount < 0 || objectCount > data.capacity()) {
            throw fail("implausible number of objects: " + objectCount);
        }
        objects = new byte[objectCount][0];

        requireCount(parameterCount, 16, "parameters");
        for (int i = 0; i < parameterCount; i++) {
            parameters.add(readParameter());
        }
        requireCount(techniqueCount, 12, "techniques");
        for (int i = 0; i < techniqueCount; i++) {
            techniques.add(readTechnique());
        }

        int blobCount = next();
        int complexCount = next();
        requireCount(blobCount, 8, "objects");
        for (int i = 0; i < blobCount; i++) {
            readObject();
        }
        requireCount(complexCount, 20, "complex states");
        for (int i = 0; i < complexCount; i++) {
            readComplexState();
        }
        return new FxEffect(parameters, techniques, Arrays.asList(objects));
    }

    private FxException fail(String message) {
        return new FxException("Effect '%s': %s".formatted(source, message));
    }

    // -------------
    // Raw access --
    // -------------

    private int word(long offset) throws FxException {
        if (offset < 0 || offset + 4 > data.capacity()) {
            throw fail("read beyond the end of the file at " + offset);
        }
        return data.getInt((int) offset);
    }

    private int next() throws FxException {
        int value = word(position);
        position += 4;
        return value;
    }

    /** Reads a word of the data area. */
    private int area(long offset) throws FxException {
        if (offset < 0 || offset + 4 > dataSize) {
            throw fail("offset %d lies outside the data area".formatted(offset));
        }
        return word(8 + offset);
    }

    private int[] areaWords(int offset, long count) throws FxException {
        if (offset < 0 || count < 0 || offset + count * 4 > dataSize) {
            throw fail("a value of %d words at %d lies outside the data area".formatted(count, offset));
        }
        int[] words = new int[(int) count];
        for (int i = 0; i < words.length; i++) {
            words[i] = data.getInt(8 + offset + i * 4);
        }
        return words;
    }

    private String areaString(int offset) throws FxException {
        int length = area(offset);
        if (length < 0 || (long) offset + 4 + length > dataSize) {
            throw fail("a string at %d lies outside the data area".formatted(offset));
        }
        return text(8 + offset + 4, length);
    }

    private String text(int offset, int length) {
        while (length > 0 && data.get(offset + length - 1) == 0) {
            length--;
        }
        return new String(data.array(), offset, length, StandardCharsets.ISO_8859_1);
    }

    /** Rejects counts that cannot fit into the rest of the file before anything is allocated for them. */
    private void requireCount(int count, int bytesEach, String what) throws FxException {
        if (count < 0 || (long) count * bytesEach > data.capacity() - position) {
            throw fail("%d %s do not fit into the rest of the file".formatted(count, what));
        }
    }

    /** Checks a block of the stream and returns its size with padding. */
    private int requireBlock(int size) throws FxException {
        long aligned = (size + 3L) & ~3L;
        if (size < 0 || position + aligned > data.capacity()) {
            throw fail("a block of %d bytes at %d lies outside the file".formatted(size, position));
        }
        return (int) aligned;
    }

    // -------------------
    // Types and values --
    // -------------------

    /** Reads a type description into {@code parameter} and returns the offset after it. */
    private int readType(int offset, Parameter parameter, int depth) throws FxException {
        if (depth > 16) {
            throw fail("structure types are nested too deeply");
        }
        parameter.type = Type.of(area(offset));
        parameter.shape = Shape.of(area(offset + 4L));
        parameter.name = areaString(area(offset + 8L));
        int semantic = area(offset + 12L);
        parameter.semantic = semantic != 0 ? areaString(semantic) : "";
        parameter.elements = area(offset + 16L);
        if (parameter.shape == null) {
            throw fail("unknown parameter class of '%s'".formatted(parameter.name));
        }
        switch (parameter.shape) {
            case STRUCT -> {
                int count = area(offset + 20L);
                if (count < 0 || count > dataSize / 20) {
                    throw fail("implausible member count " + count);
                }
                int nextOffset = offset + 24;
                List<Parameter> members = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    Parameter member = new Parameter();
                    nextOffset = readType(nextOffset, member, depth + 1);
                    members.add(member);
                }
                parameter.members = members;
                return nextOffset;
            }
            case VECTOR -> {
                // Vectors store their size the other way round than scalars and matrices
                parameter.columns = area(offset + 20L);
                parameter.rows = area(offset + 24L);
                return offset + 28;
            }
            case OBJECT -> {
                return offset + 20;
            }
            default -> {
                parameter.rows = area(offset + 20L);
                parameter.columns = area(offset + 24L);
                return offset + 28;
            }
        }
    }

    private void readValue(int offset, Parameter parameter) throws FxException {
        if (offset == 0) {
            return;
        }
        int elementCount = Math.max(parameter.elements, 1);
        if (parameter.shape != Shape.OBJECT) {
            parameter.value = areaWords(offset, parameter.numericWords());
            return;
        }
        if (parameter.type.isSampler()) {
            List<List<StateAssignment>> elements = new ArrayList<>();
            int cursor = offset;
            for (int element = 0; element < elementCount; element++) {
                int count = area(cursor);
                cursor += 4;
                if (count < 0 || count > dataSize / 16) {
                    throw fail("implausible sampler state count " + count);
                }
                List<StateAssignment> states = new ArrayList<>(count);
                for (int i = 0; i < count; i++, cursor += 16) {
                    states.add(readAssignment(area(cursor), area(cursor + 4L), area(cursor + 8L), area(cursor + 12L)));
                }
                elements.add(states);
            }
            parameter.samplerStates = elements;
            return;
        }
        parameter.value = areaWords(offset, elementCount);
        for (int id : parameter.value) {
            if (id < 0 || id >= objects.length) {
                throw fail("object id %d exceeds the object count %d".formatted(id, objects.length));
            }
        }
    }

    private StateAssignment readAssignment(int state, int index, int typeOffset, int valueOffset) throws FxException {
        StateAssignment assignment = new StateAssignment();
        assignment.state = state;
        assignment.index = index;
        Parameter valueType = new Parameter();
        readType(typeOffset, valueType, 0);
        assignment.valueType = valueType.type;
        long words = valueType.shape == Shape.OBJECT ? Math.max(valueType.elements, 1) : valueType.numericWords();
        assignment.words = areaWords(valueOffset, words);
        return assignment;
    }

    private List<Parameter> readAnnotations(int count) throws FxException {
        requireCount(count, 8, "annotations");
        List<Parameter> annotations = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Parameter annotation = new Parameter();
            int typeOffset = next();
            int valueOffset = next();
            readType(typeOffset, annotation, 0);
            readValue(valueOffset, annotation);
            annotations.add(annotation);
        }
        return annotations;
    }

    // -----------------
    // Stream records --
    // -----------------

    private Parameter readParameter() throws FxException {
        int typeOffset = next();
        int valueOffset = next();
        next(); // Flags
        int annotationCount = next();
        Parameter parameter = new Parameter();
        readType(typeOffset, parameter, 0);
        parameter.annotations = readAnnotations(annotationCount);
        readValue(valueOffset, parameter);
        return parameter;
    }

    private Technique readTechnique() throws FxException {
        Technique technique = new Technique();
        technique.name = areaString(next());
        int annotationCount = next();
        int passCount = next();
        technique.annotations = readAnnotations(annotationCount);
        requireCount(passCount, 12, "passes");
        for (int i = 0; i < passCount; i++) {
            Pass pass = new Pass();
            pass.name = areaString(next());
            int passAnnotations = next();
            int stateCount = next();
            pass.annotations = readAnnotations(passAnnotations);
            requireCount(stateCount, 16, "state assignments");
            for (int j = 0; j < stateCount; j++) {
                pass.states.add(readAssignment(next(), next(), next(), next()));
            }
            technique.passes.add(pass);
        }
        return technique;
    }

    private int[] nextWords(int byteCount) throws FxException {
        int aligned = requireBlock(byteCount);
        int[] words = new int[byteCount / 4];
        for (int i = 0; i < words.length; i++) {
            words[i] = data.getInt(position + i * 4);
        }
        position += aligned;
        return words;
    }

    private String nextString() throws FxException {
        int length = next();
        int aligned = requireBlock(length);
        String result = text(position, length);
        position += aligned;
        return result;
    }

    private void readObject() throws FxException {
        int id = next();
        int size = next();
        if (id < 0 || id >= objects.length) {
            throw fail("object %d exceeds the object count %d".formatted(id, objects.length));
        }
        int aligned = requireBlock(size);
        objects[id] = Arrays.copyOfRange(data.array(), position, position + size);
        position += aligned;
    }

    private void readComplexState() throws FxException {
        int technique = next();
        int index = next();
        int element = next();
        int state = next();
        int kind = next();
        StateAssignment assignment = findAssignment(technique, index, element, state);
        switch (kind) {
            case COMPLEX_PARAMETER -> {
                assignment.kind = ValueKind.PARAMETER;
                assignment.parameter = nextString();
            }
            case COMPLEX_ARRAY_SELECTOR -> {
                int size = next();
                int end = position + requireBlock(size);
                assignment.kind = ValueKind.ARRAY_SELECTOR;
                assignment.parameter = nextString();
                if (position > end) {
                    throw fail("malformed array selector");
                }
                assignment.code = nextWords(end - position);
            }
            case COMPLEX_CODE -> {
                assignment.code = nextWords(next());
                int first = assignment.code.length == 0 ? 0 : assignment.code[0];
                int versionType = first >>> 16;
                if (first == PRESHADER_VERSION) {
                    assignment.kind = ValueKind.EXPRESSION;
                } else if (versionType == 0xFFFE || versionType == 0xFFFF) {
                    assignment.kind = ValueKind.SHADER_CODE;
                } else {
                    throw fail("unknown code blob (first word 0x%08x)".formatted(first));
                }
            }
            default -> throw fail("unknown complex state kind " + kind);
        }
    }

    private StateAssignment findAssignment(int technique, int index, int element, int state) throws FxException {
        try {
            if (technique == NO_TECHNIQUE) {
                return parameters.get(index).samplerStates.get(element).get(state);
            }
            return techniques.get(technique).passes.get(index).states.get(state);
        } catch (IndexOutOfBoundsException e) {
            throw fail("complex state refers to a missing assignment %d.%d.%d.%d"
                    .formatted(technique, index, element, state));
        }
    }
}
