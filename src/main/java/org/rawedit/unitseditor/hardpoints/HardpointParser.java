package org.rawedit.unitseditor.hardpoints;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.error.problems.DisplayableProblem;
import org.rawedit.unitseditor.error.problems.HardpointNotFoundProblem;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.unit.Unit;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

public final class HardpointParser {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Parses the hardpoints of a unit.
     *
     * @param unit     The unit to parse the hardpoints for.
     * @param callback A callback to report progress. The first parameter is a message, the second is a progress value
     *                 between 0 and 1.
     *
     * @return A list of parsed hardpoints.
     */
    public static List<Hardpoint> parseUnitHardpoints(Unit unit, BiConsumer<String, Double> callback) {
        long startTime = System.currentTimeMillis();
        ArrayList<Hardpoint> result = new ArrayList<>();
        if (unit.hasTag(Tags.HARDPOINTS)) {
            // In an optimal setup every hardpoint of a unit is inside the same file, so the document must only be parsed once.
            // But not every setup is optimal. The code looks if the look upped file changes and reparses if necessary.
            ArrayList<File> files = new ArrayList<>();
            @SuppressWarnings("unchecked")
            List<String> hardpoints = (List<String>) unit.getTag(Tags.HARDPOINTS, List.class);
            result.ensureCapacity(hardpoints.size());

            if (callback != null) callback.accept("Gathering Hardpoint Files...", 0d);

            for (String hardpointName : hardpoints) {
                List<File> lookup = Instance.lookupHardpointIdentifier(hardpointName.trim());
                if (lookup.size() > 1) {
                    log.warning("Multiple files found for hardpoint identifier '%s'".formatted(hardpointName));
                }
                if (lookup.isEmpty()) {
                    log.warning("Hardpoint %s could not be found.".formatted(hardpointName));
                    unit.getProblems().add(new HardpointNotFoundProblem(unit, hardpointName));
                    continue;
                }
                if (!files.contains(lookup.getFirst()))
                    files.add(lookup.getFirst());

                if (callback != null)
                    callback.accept("Gathering Hardpoint Files...", (double) files.size() / hardpoints.size());
            }

            if (callback != null) callback.accept("Parsing Hardpoint Files...", 0d);

            // Parse the Hardpoint Files
            for (File hardpointFile : files) {
                DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
                try {
                    DocumentBuilder builder = builderFactory.newDocumentBuilder();
                    Document xml = builder.parse(hardpointFile);
                    Element root = xml.getDocumentElement();
                    NodeList nodes = root.getChildNodes();
                    for (int i = 0; i < nodes.getLength(); i++) {
                        if (nodes.item(i).getNodeType() == Node.ELEMENT_NODE) {
                            Element hardpointNode = (Element) nodes.item(i);
                            // Check if the node is really a hardpoint
                            if (hardpointNode.getTagName().equalsIgnoreCase(Tags.HARDPOINT)
                                    && hardpointNode.hasAttribute("Name")) {
                                String name = hardpointNode.getAttribute("Name");
                                // See if this hardpoint is one of the requested ones
                                if (hardpoints.contains(name)) {
                                    Hardpoint hardpoint = new Hardpoint(unit);
                                    hardpoint.parse(hardpointNode);
                                    result.add(hardpoint);

                                    if (callback != null)
                                        callback.accept("Parsing Hardpoint Files...",
                                                (double) result.size() / hardpoints.size());
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    log.error("Failed to parse hardpoint file: %s"
                            .formatted(hardpointFile.getAbsolutePath()));
                    log.error(e);
                }
            }
        }

        if (callback != null) callback.accept("Done.", 1d);

        long requiredTime = System.currentTimeMillis() - startTime;
        log.debug("Parsed %d hardpoints for unit '%s' in %d ms"
                .formatted(result.size(), unit.getName(), requiredTime));

        return result;
    }

}
