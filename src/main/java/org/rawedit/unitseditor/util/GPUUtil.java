package org.rawedit.unitseditor.util;

import org.rawedit.logging.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class GPUUtil {

    private static final Logger log = Logger.getClientInstance();

    public static String getVendor(String vendor) {
        return switch (vendor) {
            case "0x8086" -> "Intel";
            case "0x1002" -> "AMD";
            case "0x10de" -> "NVIDIA";
            default -> vendor;
        };
    }

    // ────────────────────
    // Unix Systems Only ──
    // ────────────────────

    /**
     * Returns a list of available GPU device names by reading /sys/class/drm. Works without any external tools.
     *
     * @return list of GPU names, e.g. ["Intel UHD Graphics", "NVIDIA RTX 4000"]
     */
    public static List<GPUInfo> unixListAvailableGpus() {
        List<GPUInfo> gpus = new ArrayList<>();
        Path drmPath = Path.of("/sys/class/drm");

        try (var stream = Files.newDirectoryStream(drmPath, "card[0-9]")) {
            for (Path card : stream) {
                Path vendorPath = card.resolve("device/vendor");
                String vendor = card.getFileName().toString();
                if (Files.exists(vendorPath)) {
                    vendor = Files.readString(vendorPath).trim();
                }
                Path devicePath = card.resolve("device/device");
                String device = "null";
                if (Files.exists(devicePath)) {
                    device = Files.readString(devicePath).trim();
                }
                String name = unixLookupPciName(vendor, device);
                gpus.add(new GPUInfo(vendor, getVendor(vendor), device, name));
            }
        } catch (IOException e) {
            log.error("Failed to list GPUs");
            log.error(e);
        }

        return gpus;
    }

    /**
     * Looks up a GPU name from the local PCI ID database.
     *
     * @param vendorId the vendor ID hex string (e.g. "8086")
     * @param deviceId the device ID hex string (e.g. "1234")
     *
     * @return the GPU name, or null if not found
     */
    public static String unixLookupPciName(String vendorId, String deviceId) throws IOException {
        List<Path> candidates = List.of(
                Path.of("/usr/share/misc/pci.ids"),
                Path.of("/usr/share/hwdata/pci.ids")
        );

        Path pciIds = candidates.stream()
                .filter(Files::exists)
                .findFirst()
                .orElse(null);

        if (pciIds == null) return null;

        boolean inVendor = false;
        for (String line : Files.readAllLines(pciIds)) {
            if (line.startsWith(vendorId.replace("0x", "").toLowerCase())) {
                inVendor = true;
                continue;
            }
            if (inVendor) {
                if (line.startsWith("\t" + deviceId.replace("0x", "").toLowerCase())) {
                    String name = line.substring(7).trim(); // Skip "\tXXXX  "
                    if (name.contains("[") && name.contains("]")) { // Extract real name from brackets: [...]
                        name = name.substring(name.indexOf("[") + 1, name.indexOf("]"));
                    }
                    return name;
                }
                // Left vendor block
                if (!line.startsWith("\t") && !line.startsWith("#")) {
                    break;
                }
            }
        }
        return null;
    }

    // ───────────────────
    // Internal Classes ──
    // ───────────────────

    public record GPUInfo(String vendor, String vendorName, String device, String name) {

    }
}
