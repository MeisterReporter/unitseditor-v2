package org.rawedit.unitseditor.components.editors.common;

import java.nio.charset.StandardCharsets;

/**
 * Names the type of a binary file by its first bytes.
 */
public final class FileSignature {

    private static final String[][] SIGNATURES = {
            {"MZ", "Windows EXE/DLL"},
            {"8BPS", "Adobe Photoshop (PSD)"},
            {"PDN3", "Paint.NET (PDN)"},
            {"PK\u0003\u0004", "ZIP (XLSX, ODS, …)"},
            {"DDS ", "DirectDraw Surface (DDS)"},
            {"BIK", "Bink 1"},
            {"KB2", "Bink 2"},
            {"RIFF", "RIFF (WAV, AVI, …)"},
            {"\u0089PNG", "PNG"},
            {"\u00FF\u00D8\u00FF", "JPEG"},
            {"ID3", "MP3"},
            {"OggS", "Ogg"},
            {"GIF8", "GIF"},
            {"%PDF", "PDF"},
            {"\u00D0\u00CF\u0011\u00E0", "OLE (DOC, XLS, …)"},
            {"\u0001\u0009\u00FF\u00FE", "Direct3D 9 Effect (FXO)"},
            {"DXBC", "Direct3D Shader (DXBC)"},
            {"\u007FELF", "ELF"},
            {"Rar!", "RAR"},
            {"7z\u00BC\u00AF", "7-Zip"},
    };

    private FileSignature() {
    }

    /**
     * The name of the type, null if it is unknown.
     */
    public static String detect(byte[] data) {
        String start = new String(data, 0, Math.min(data.length, 8), StandardCharsets.ISO_8859_1);
        for (String[] signature : SIGNATURES) {
            if (start.startsWith(signature[0])) {
                return signature[1];
            }
        }
        return isChunkFile(data) ? "Alamo Chunks" : null;
    }

    /**
     * Whether the data consists of the chunks of Petroglyph's files: number, size (highest bit = container), content.
     */
    private static boolean isChunkFile(byte[] data) {
        long position = 0;
        int count = 0;
        while (position + 8 <= data.length && count < 1000) {
            long size = 0;
            for (int i = 3; i >= 0; i--) {
                size = size << 8 | data[(int) position + 4 + i] & 0xFF;
            }
            position += 8 + (size & 0x7FFFFFFF);
            count++;
        }
        return count > 0 && position == data.length;
    }
}
