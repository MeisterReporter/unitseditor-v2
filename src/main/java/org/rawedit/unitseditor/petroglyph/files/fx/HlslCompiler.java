package org.rawedit.unitseditor.petroglyph.files.fx;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.PointerByReference;
import org.rawedit.logging.Logger;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Compiles HLSL to Direct3D 9 byte code with a compiler that is installed on the computer: {@code d3dcompiler_47.dll}
 * on Windows, vkd3d-shader elsewhere. Neither is part of the program, so there may be none.
 */
final class HlslCompiler {

    private static final Logger log = Logger.getClientInstance();

    /** Accepts sources written for the compilers of the time. */
    private static final int D3DCOMPILE_ENABLE_BACKWARDS_COMPATIBILITY = 1 << 12;
    /** Places in the table of functions of an ID3DBlob. */
    private static final int BLOB_RELEASE = 2;
    private static final int BLOB_POINTER = 3;
    private static final int BLOB_SIZE = 4;

    private static final int VKD3D_STRUCTURE_COMPILE_INFO = 0;
    private static final int VKD3D_STRUCTURE_HLSL_SOURCE_INFO = 6;
    private static final int VKD3D_SOURCE_HLSL = 2;
    private static final int VKD3D_TARGET_D3D_BYTECODE = 4;
    private static final int VKD3D_LOG_ERROR = 1;

    /** A number with a decimal point, but not a component of a number like {@code 1.xxx}. */
    private static final Pattern DECIMAL =
            Pattern.compile("(?<![\\w.])(\\d*)\\.(\\d*)([eE][+-]?\\d+)?(?![\\w.&&[^fFhHlL]])");

    /** Found when it is needed for the first time, {@code null} if there is none. */
    private static final class Holder {
        static final NativeLibrary LIBRARY = find();

        private static NativeLibrary find() {
            // The structures below are laid out for 64 bit
            if (Native.POINTER_SIZE != 8) {
                return null;
            }
            String[] names = Platform.isWindows() ? new String[]{"d3dcompiler_47"}
                    : new String[]{"libvkd3d-shader.so.1", "vkd3d-shader"};
            for (String name : names) {
                try {
                    NativeLibrary library = NativeLibrary.getInstance(name);
                    library.getFunction(Platform.isWindows() ? "D3DCompile" : "vkd3d_shader_compile");
                    return library;
                } catch (UnsatisfiedLinkError e) {
                    log.debug("HLSL compiler %s: %s".formatted(name, e.getMessage()));
                }
            }
            return null;
        }
    }

    private HlslCompiler() {
    }

    static boolean isAvailable() {
        return Holder.LIBRARY != null;
    }

    /**
     * Whether whole effects can be compiled ({@code fx_2_0}).
     */
    static boolean canCompileEffects() {
        return isAvailable() && Platform.isWindows();
    }

    /**
     * Compiles a shader, or an effect if the profile is {@code fx_2_0}.
     *
     * @param source  preprocessed source
     * @param entry   name of the function, {@code null} for an effect
     * @param profile e.g. {@code vs_2_0}
     *
     * @throws FxException with the messages of the compiler
     */
    static byte[] compile(String source, String entry, String profile) throws FxException {
        if (!isAvailable()) {
            throw new FxException("the source has to be compiled, but there is no HLSL compiler (%s)".formatted(
                    Platform.isWindows() ? "d3dcompiler_47.dll" : "libvkd3d-shader.so.1"));
        }
        return Platform.isWindows() ? compileD3D(source, entry, profile) : compileVkd3d(source, entry, profile);
    }

    private static Memory memoryOf(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.ISO_8859_1);
        Memory memory = new Memory(bytes.length + 1L);
        memory.write(0, bytes, 0, bytes.length);
        memory.setByte(bytes.length, (byte) 0);
        return memory;
    }

    // ----------
    // Windows --
    // ----------

    private static byte[] compileD3D(String source, String entry, String profile) throws FxException {
        Memory code = memoryOf(source);
        PointerByReference result = new PointerByReference();
        PointerByReference messages = new PointerByReference();
        int status = Holder.LIBRARY.getFunction("D3DCompile").invokeInt(new Object[]{code,
                code.size() - 1, null, null, null, entry, profile,
                D3DCOMPILE_ENABLE_BACKWARDS_COMPATIBILITY, 0, result, messages});
        byte[] message = takeBlob(messages.getValue());
        byte[] bytes = takeBlob(result.getValue());
        if (status < 0 || bytes == null) {
            throw new FxException(message == null ? "D3DCompile failed with 0x%08X".formatted(status)
                    : new String(message, StandardCharsets.ISO_8859_1).replace("\0", "").strip());
        }
        return bytes;
    }

    /** Copies the content of an ID3DBlob and releases it. */
    private static byte[] takeBlob(Pointer blob) {
        if (blob == null) {
            return null;
        }
        Pointer table = blob.getPointer(0);
        Object[] self = {blob};
        Pointer data = method(table, BLOB_POINTER).invokePointer(self);
        long size = method(table, BLOB_SIZE).invokeLong(self);
        byte[] bytes = data == null ? null : data.getByteArray(0, Math.toIntExact(size));
        method(table, BLOB_RELEASE).invokeInt(self);
        return bytes;
    }

    private static Function method(Pointer table, int index) {
        return Function.getFunction(table.getPointer((long) index * Native.POINTER_SIZE));
    }

    // --------
    // vkd3d --
    // --------

    /**
     * Writes {@code 0.5f} as {@code 05e-1f}. vkd3d-shader reads numbers with the locale of the process, which Java sets
     * to that of the user: where a comma separates the decimals, 0.5 would become 0.
     */
    static String withoutDecimalPoints(String source) {
        return DECIMAL.matcher(source).replaceAll(match -> {
            String fraction = match.group(2);
            int exponent = match.group(3) == null ? 0 : Integer.parseInt(match.group(3).substring(1));
            String digits = match.group(1) + fraction;
            return digits.isEmpty() ? match.group() : digits + "e" + (exponent - fraction.length());
        });
    }

    private static byte[] compileVkd3d(String source, String entry, String profile) throws FxException {
        Memory code = memoryOf(withoutDecimalPoints(source));
        Memory entryName = memoryOf(entry);
        Memory profileName = memoryOf(profile);
        Memory sourceName = memoryOf("effect");

        // struct vkd3d_shader_hlsl_source_info
        Memory hlsl = new Memory(48);
        hlsl.clear();
        hlsl.setInt(0, VKD3D_STRUCTURE_HLSL_SOURCE_INFO);
        hlsl.setPointer(16, entryName);
        hlsl.setPointer(40, profileName);

        // struct vkd3d_shader_compile_info
        Memory info = new Memory(72);
        info.clear();
        info.setInt(0, VKD3D_STRUCTURE_COMPILE_INFO);
        info.setPointer(8, hlsl);
        info.setPointer(16, code);
        info.setLong(24, code.size() - 1);
        info.setInt(32, VKD3D_SOURCE_HLSL);
        info.setInt(36, VKD3D_TARGET_D3D_BYTECODE);
        info.setInt(52, VKD3D_LOG_ERROR);
        info.setPointer(56, sourceName);

        // struct vkd3d_shader_code
        Memory result = new Memory(16);
        result.clear();
        PointerByReference messages = new PointerByReference();
        int status = Holder.LIBRARY.getFunction("vkd3d_shader_compile")
                .invokeInt(new Object[]{info, result, messages});
        String message = "";
        if (messages.getValue() != null) {
            message = messages.getValue().getString(0).strip();
            Holder.LIBRARY.getFunction("vkd3d_shader_free_messages").invokeVoid(new Object[]{messages.getValue()});
        }
        if (status < 0) {
            throw new FxException(message.isEmpty() ? "vkd3d-shader failed with " + status : message);
        }
        byte[] bytes = result.getPointer(0).getByteArray(0, Math.toIntExact(result.getLong(8)));
        Holder.LIBRARY.getFunction("vkd3d_shader_free_shader_code").invokeVoid(new Object[]{result});
        return bytes;
    }
}
