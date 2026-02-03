package org.rawedit.unitseditor.unit;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import org.rawedit.javafx.DialogBuilder;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.util.ErrorUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class UnitParser {

    private static final Logger log = Logger.getClientInstance();

    public static <T extends Unit> T parseUnit(Element rootElement, Class<T> unitClass) {
        try {
            T unit = unitClass.getDeclaredConstructor().newInstance();
            unit.parse(rootElement);
            unit.validate((ok) -> Platform.runLater(() -> {
                if (!ok) {
                    new DialogBuilder()
                            .setAlertType(Alert.AlertType.WARNING)
                            .setTitle("Unit Error")
                            .setHeaderText("Error Loading Unit Content")
                            .setContentText("Could not load unit content")
                            .build()
                            .showAndWait();
                }
            }));
            return unit;
        } catch (Exception e) {
            log.error("Error while loading unit");
            log.error(e);
            new DialogBuilder()
                    .setAlertType(Alert.AlertType.WARNING)
                    .setTitle("Unit Error")
                    .setHeaderText("Error Loading Unit Content")
                    .setContentText(ErrorUtil.getErrorStack(e))
                    .build()
                    .showAndWait();
            return null;
        }
    }

    public static <T extends Unit> List<T> parseUnits(File unitPath, BiConsumer<Integer, Integer> callback) {
        long startTime = System.currentTimeMillis();
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            Node rootChild = xml.getDocumentElement();
            ArrayList<Integer> tagIndex = getValidChildCount(rootChild.getChildNodes());
            List<T> units = new ArrayList<>();
            for (int i = 0; i < tagIndex.size(); i++) {
                int index = tagIndex.get(i);
                Element unitElement = (Element) rootChild.getChildNodes().item(index);
                Class<?> clazz;
                try {
                    clazz = findUnitClassByName(unitElement.getTagName());
                } catch (ClassNotFoundException | NoClassDefFoundError e) {
                    clazz = Unit.class;
                    log.warning("Unknown unit type: %s, defaulting to base Unit class."
                            .formatted(unitElement.getTagName()));
                }
                @SuppressWarnings("unchecked")
                Class<T> unitClass = (Class<T>) (Unit.class.isAssignableFrom(clazz) ? clazz : Unit.class);
                if (callback != null) {
                    callback.accept(i + 1, tagIndex.size());
                }
                units.add(parseUnit(unitElement, unitClass));
            }
            log.debug("Parsing %s Units took %s ms"
                    .formatted(units.size(), (System.currentTimeMillis() - startTime)));
            return units;
        } catch (Exception e) {
            log.error("Could not parse units from file: %s".formatted(unitPath.getAbsolutePath()));
            log.error(e);
        }
        return new ArrayList<>();
    }

    public static <T extends Unit> T findUnitByName(String unitName) {
        long startTime = System.currentTimeMillis();
        List<File> identifiers = Instance.lookupUnitIdentifier(unitName);
        if (identifiers.isEmpty()) return null;
        File file = identifiers.getFirst();
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(file);
            Node rootChild = xml.getDocumentElement();
            ArrayList<Integer> tagIndex = getValidChildCount(rootChild.getChildNodes());
            for (Integer index : tagIndex) {
                Element unitElement = (Element) rootChild.getChildNodes().item(index);
                if (unitElement.hasAttribute("Name") && unitElement.getAttribute("Name").equals(unitName)) {
                    Class<?> clazz;
                    try {
                        clazz = findUnitClassByName(unitElement.getTagName());
                    } catch (ClassNotFoundException | NoClassDefFoundError e) {
                        clazz = Unit.class;
                        log.warning("Unknown unit type: %s, defaulting to base Unit class."
                                .formatted(unitElement.getTagName()));
                    }
                    @SuppressWarnings("unchecked")
                    Class<T> unitClass = (Class<T>) (Unit.class.isAssignableFrom(clazz) ? clazz : Unit.class);
                    log.debug("Finding Unit '%s' took %s ms"
                            .formatted(unitName, (System.currentTimeMillis() - startTime)));
                    return parseUnit(unitElement, unitClass);
                }
            }
        } catch (Exception e) {
            log.error("Could not parse units from file: %s".formatted(file.getAbsolutePath()));
            log.error(e);
        }
        return null;
    }

    public static boolean isUnitFile(File unitPath) {
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            Node rootChild = xml.getDocumentElement();
            ArrayList<Integer> tagIndex = getValidChildCount(rootChild.getChildNodes());
            return !tagIndex.isEmpty();
        } catch (Exception e) {
            log.error("Error while checking %s for units".formatted(unitPath.getName()));
            log.error(e);
        }
        return false;
    }

    public static Element getRoot(File unitPath) {
        DocumentBuilderFactory builderFactory = DocumentBuilderFactory.newInstance();
        try {
            DocumentBuilder builder = builderFactory.newDocumentBuilder();
            Document xml = builder.parse(unitPath);
            return xml.getDocumentElement();
        } catch (Exception e) {
            log.error("Could not parse units from file: %s".formatted(unitPath.getAbsolutePath()));
            log.error(e);
        }
        return null;
    }

    private static ArrayList<Integer> getValidChildCount(NodeList nodeList) {
        ArrayList<Integer> validIndices = new ArrayList<>();
        int length = nodeList.getLength();

        for (int i = 0; i < length; i++) {
            if (nodeList.item(i).getNodeType() == Node.ELEMENT_NODE) {
                Element element = (Element) nodeList.item(i);
                if (UnitType.isType(element.getTagName()))
                    validIndices.add(i);
            }
        }
        return validIndices;
    }

    private static Class<?> findUnitClassByName(String tagName) throws ClassNotFoundException {
        try {
            // First try exact match (fast path)
            return Class.forName("org.rawedit.unitseditor.unit." + tagName);
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            // Fallback: case-insensitive search
            String lowerTagName = tagName.toLowerCase();
            try {
                // Get all classes in the package
                ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
                String packagePath = "org/rawedit/unitseditor/unit";
                java.net.URL packageUrl = classLoader.getResource(packagePath);

                if (packageUrl != null) {
                    File packageDir = new File(packageUrl.getFile());
                    if (packageDir.isDirectory()) {
                        File[] files = packageDir.listFiles((dir, name) -> name.endsWith(".class"));
                        if (files != null) {
                            for (File file : files) {
                                String className = file.getName().replace(".class", "");
                                if (className.toLowerCase().equals(lowerTagName)) {
                                    return Class.forName("org.rawedit.unitseditor.unit." + className);
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        throw new ClassNotFoundException();
    }
}
