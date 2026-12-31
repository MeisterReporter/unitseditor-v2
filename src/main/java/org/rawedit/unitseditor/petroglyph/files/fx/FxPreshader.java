package org.rawedit.unitseditor.petroglyph.files.fx;

import java.util.List;

/**
 * A preshader ({@code FX20} blob): the part of an effect the compiler moved from the GPU to the CPU, e.g.
 * {@code AlphaBlendEnable = (Diffuse.w < 1.0f)} or a product of two uniforms inside a shader.
 */
public final class FxPreshader {

    private static final int TAG_CLIT = 0x54494C43;
    private static final int TAG_FXLC = 0x434C5846;
    private static final int TAG_PRSI = 0x49535250;
    /** Far above anything the compiler produces. */
    private static final int MAX_REGISTERS = 4096;

    private static final int FILE_LITERAL = 1;
    private static final int FILE_CONSTANT = 2;
    private static final int FILE_OUTPUT = 4;
    private static final int FILE_TEMPORARY = 7;

    private static final int OPCODE_DOT = 0x500;

    private record Operand(int file, int address) {
    }

    private record Instruction(int opcode, int components, boolean scalarFirst, Operand[] sources, Operand target) {
    }

    private final float[] literals;
    private final List<FxConstant> constants;
    private final Instruction[] instructions;
    private final int temporaryCount;
    private final int outputCount;
    private final int inputFloats;
    /** Shader registers the outputs belong to, only for a preshader embedded in a shader. */
    private final int firstRegister;
    private final int registerCount;

    /**
     * Decodes a preshader.
     *
     * @param blob the token stream, starting with its version word
     */
    public FxPreshader(int[] blob) throws FxException {
        int[] literalWords = findSection(blob, TAG_CLIT);
        if (literalWords != null && literalWords.length > 0) {
            int count = literalWords[0];
            if (count < 0 || count * 2L > literalWords.length - 1) {
                throw new FxException("preshader literal table is truncated");
            }
            literals = new float[count];
            for (int i = 0; i < count; i++) {
                long bits = literalWords[1 + i * 2] & 0xFFFFFFFFL | (long) literalWords[2 + i * 2] << 32;
                literals[i] = (float) Double.longBitsToDouble(bits);
            }
        } else {
            literals = new float[0];
        }

        int[] table = findSection(blob, FxConstant.TAG_CTAB);
        constants = table == null ? List.of() : FxConstant.parseTable(table);
        int registers = 0;
        for (FxConstant constant : constants) {
            registers = Math.max(registers, constant.register() + constant.registerCount());
        }
        inputFloats = registers * 4;

        int[] shaderRegisters = findSection(blob, TAG_PRSI);
        firstRegister = shaderRegisters != null && shaderRegisters.length >= 4 ? shaderRegisters[0] : 0;
        registerCount = shaderRegisters != null && shaderRegisters.length >= 4 ? shaderRegisters[3] : 0;

        int[] code = findSection(blob, TAG_FXLC);
        if (code == null || code.length == 0) {
            throw new FxException("preshader has no code section");
        }
        if (code[0] < 0 || code[0] > code.length) {
            throw new FxException("implausible preshader instruction count " + code[0]);
        }
        instructions = new Instruction[code[0]];
        int temporaries = 0;
        int outputs = 0;
        int[] position = {1};
        try {
            for (int i = 0; i < instructions.length; i++) {
                int token = code[position[0]++];
                int sourceCount = code[position[0]++];
                if (sourceCount < 0 || sourceCount > 3) {
                    throw new FxException("preshader instruction %d has %d sources".formatted(i, sourceCount));
                }
                Operand[] sources = new Operand[sourceCount];
                for (int j = 0; j < sourceCount; j++) {
                    sources[j] = readOperand(code, position);
                }
                Operand target = readOperand(code, position);
                int opcode = token >>> 20 & 0x7FF;
                int components = token & 0xFFFF;
                int written = target.address + (opcode == OPCODE_DOT ? 1 : Math.max(components, 1));
                if (target.address < 0 || written > MAX_REGISTERS) {
                    throw new FxException("preshader writes beyond its registers");
                }
                if (target.file == FILE_TEMPORARY) {
                    temporaries = Math.max(temporaries, written);
                } else if (target.file == FILE_OUTPUT) {
                    outputs = Math.max(outputs, written);
                } else {
                    throw new FxException("preshader writes register file " + target.file);
                }
                instructions[i] = new Instruction(opcode, components, token < 0, sources, target);
            }
        } catch (ArrayIndexOutOfBoundsException e) {
            throw new FxException("preshader code is truncated", e);
        }
        temporaryCount = temporaries;
        outputCount = outputs;
    }

    private static Operand readOperand(int[] code, int[] position) throws FxException {
        if (code[position[0]++] != 0) {
            throw new FxException("indexed preshader operands are not supported");
        }
        return new Operand(code[position[0]++], code[position[0]++]);
    }

    /**
     * Finds a comment with this tag at the start of a token stream.
     *
     * @return the words after the tag, or {@code null}
     */
    static int[] findSection(int[] blob, int tag) {
        int position = 1; // Skip the version
        while (position + 1 < blob.length && (blob[position] & 0xFFFF) == 0xFFFE) {
            int length = blob[position] >>> 16 & 0x7FFF;
            if (length == 0 || position + 1 + length > blob.length) {
                break;
            }
            if (blob[position + 1] == tag) {
                return java.util.Arrays.copyOfRange(blob, position + 2, position + 1 + length);
            }
            position += 1 + length;
        }
        return null;
    }

    /** The parameters the preshader reads. */
    public List<FxConstant> getConstants() {
        return constants;
    }

    /** Size of the array expected by {@link #evaluate}. */
    public int getInputFloats() {
        return inputFloats;
    }

    public int getFirstRegister() {
        return firstRegister;
    }

    public int getRegisterCount() {
        return registerCount;
    }

    /**
     * Runs the preshader.
     *
     * @param inputs constant registers, filled according to {@link #getConstants()}
     *
     * @return the output registers
     */
    public float[] evaluate(float[] inputs) throws FxException {
        float[] temporaries = new float[temporaryCount];
        float[] outputs = new float[outputCount];
        for (Instruction instruction : instructions) {
            float[] target = instruction.target.file == FILE_OUTPUT ? outputs : temporaries;
            if (instruction.opcode == OPCODE_DOT) {
                float sum = 0f;
                for (int c = 0; c < instruction.components; c++) {
                    sum += read(instruction.sources[0], c, inputs, temporaries, outputs)
                            * read(instruction.sources[1], c, inputs, temporaries, outputs);
                }
                target[instruction.target.address] = sum;
                continue;
            }
            float[] a = new float[3];
            for (int c = 0; c < instruction.components; c++) {
                for (int s = 0; s < instruction.sources.length; s++) {
                    int component = s == 0 && instruction.scalarFirst ? 0 : c;
                    a[s] = read(instruction.sources[s], component, inputs, temporaries, outputs);
                }
                target[instruction.target.address + c] = apply(instruction.opcode, a);
            }
        }
        return outputs;
    }

    private float read(Operand operand, int component, float[] inputs, float[] temporaries, float[] outputs)
            throws FxException {
        int address = operand.address + component;
        float[] file = switch (operand.file) {
            case FILE_LITERAL -> literals;
            case FILE_CONSTANT -> inputs;
            case FILE_TEMPORARY -> temporaries;
            case FILE_OUTPUT -> outputs;
            default -> throw new FxException("preshader reads register file " + operand.file);
        };
        return address >= 0 && address < file.length ? file[address] : 0f;
    }

    private static float apply(int opcode, float[] a) throws FxException {
        return switch (opcode) {
            case 0x100 -> a[0];
            case 0x101 -> -a[0];
            case 0x103 -> a[0] == 0f ? Float.POSITIVE_INFINITY : 1f / a[0];
            case 0x104 -> (float) (a[0] - Math.floor(a[0]));
            case 0x105 -> (float) Math.pow(2, a[0]);
            case 0x106 -> a[0] == 0f ? Float.NEGATIVE_INFINITY : (float) (Math.log(Math.abs(a[0])) / Math.log(2));
            case 0x107 -> a[0] == 0f ? Float.POSITIVE_INFINITY : (float) (1 / Math.sqrt(Math.abs(a[0])));
            case 0x108 -> (float) Math.sin(a[0]);
            case 0x109 -> (float) Math.cos(a[0]);
            case 0x10a -> (float) Math.asin(a[0]);
            case 0x10b -> (float) Math.acos(a[0]);
            case 0x10c -> (float) Math.atan(a[0]);
            case 0x112 -> (float) Math.sqrt(Math.abs(a[0]));
            case 0x139 -> (float) Math.floor(a[0]);
            case 0x13a -> (float) Math.ceil(a[0]);
            case 0x200 -> Math.min(a[0], a[1]);
            case 0x201 -> Math.max(a[0], a[1]);
            case 0x202 -> a[0] < a[1] ? 1f : 0f;
            case 0x203 -> a[0] >= a[1] ? 1f : 0f;
            case 0x204 -> a[0] + a[1];
            case 0x205 -> a[0] * a[1];
            case 0x206 -> (float) Math.atan2(a[0], a[1]);
            case 0x208 -> a[0] / a[1];
            case 0x301 -> a[0] != 0f ? a[1] : a[2];
            default -> throw new FxException("preshader opcode 0x%x is not implemented".formatted(opcode));
        };
    }
}
