package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.settings.Language;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Inspired by Android, written and designed by Nikias Ott
 *
 * @author Meister Reporter
 */
public class LangClass {

    private static final Logger log = Logger.getClientInstance();

    public static final String[] langOptions = {"en", "de"};
    public static final String[] langOptionNames = {"English", "Deutsch"};

    public static String getString(String name) {
        try {
            String settingsLang = OldSettings.getProperty(OldSettings.SELECTED_LANGUAGE);
            String langFile = Language.getLocale().getCountry();
            if (settingsLang != null && !settingsLang.isEmpty()) {
                langFile = settingsLang;
            }
            if (!langFile.equalsIgnoreCase("de")) {
                langFile = "EN";
            }
            InputStream is = LangClass.class.getResourceAsStream("/lang/" + langFile.toUpperCase() + ".xml");
            Document doc = null;
            DocumentBuilderFactory docBuilderFactory = DocumentBuilderFactory.newInstance();
            try {
                DocumentBuilder docBuilder = docBuilderFactory.newDocumentBuilder();
                doc = docBuilder.parse(is);
            } catch (Exception e) {
                return "Error lang file conversion failed " + e.toString() + ". File " + langFile;
            }
            if (doc != null) {
                NodeList list = doc.getElementsByTagName("item");
                for (int i = 0; i < list.getLength(); i++) {
                    Node nodeAttribute = list.item(i).getAttributes().getNamedItem("name");
                    if (nodeAttribute != null && nodeAttribute.getNodeValue().equals(name)) {
                        return list.item(i).getTextContent();
                    }
                }
                return "Could not find tag";
            } else {
                return "Error could not read lang tag";
            }
        } catch (Exception e) {
            log.error("Error finding tag with name " + name);
            return "Could not find tag";
        }
    }

    public static String getAvailableLanguage() {
        String langFile = Language.getLocale().getCountry();
        if (!langFile.equalsIgnoreCase("de")) {
            langFile = "EN";
        }
        return langFile;
    }

    public static String[] getStringArray(String name) {
        try {
            String settingsLang = OldSettings.getProperty(OldSettings.SELECTED_LANGUAGE);
            String langFile = Language.getLocale().getCountry();
            if (settingsLang != null && !settingsLang.isEmpty()) {
                langFile = settingsLang;
            }
            if (!langFile.equalsIgnoreCase("de")) {
                langFile = "EN";
            }
            InputStream is = LangClass.class.getResourceAsStream("/lang/" + langFile.toUpperCase() + ".xml");
            Document doc = null;
            DocumentBuilderFactory docBuilderFactory = DocumentBuilderFactory.newInstance();
            try {
                DocumentBuilder docBuilder = docBuilderFactory.newDocumentBuilder();
                doc = docBuilder.parse(is);
            } catch (Exception e) {
                log.error("Error lang file conversion failed ");
                log.error(e);
                return new String[]{"Error lang file conversion failed " + e.toString()};
            }
            if (doc != null) {
                NodeList list = doc.getElementsByTagName("item-array");
                for (int i = 0; i < list.getLength(); i++) {
                    if (list.item(i).getAttributes().getNamedItem("name").getNodeValue().equals(name)) {
                        ArrayList<String> result = new ArrayList<>();
                        NodeList itemArray = ((Element) list.item(i)).getElementsByTagName("item");
                        for (int j = 0; j < itemArray.getLength(); j++) {
                            result.add(itemArray.item(j).getTextContent());
                        }
                        return LangClass.getStringArray(result);
                    }
                }
                return new String[]{"Could not find tag"};
            } else {
                return new String[]{"Error could not read lang tag"};
            }
        } catch (Exception e) {
            log.error("Error finding tag with name " + name);
            return new String[]{"Could not find tag"};
        }
    }

    public static String getString(String name, Object... objects) {
        String basis = getString(name);
        String[] split = basis.split("%");
        StringBuilder result = new StringBuilder(split[0]);
        if (objects.length < (split.length - 1)) {
            log.warning("The count of the variables to insert does not match with the count of the spots to replace");
            return basis;
        }
        for (int i = 1; i < split.length; i++) {
            String process = split[i];
            String replaceType = getReplaceType(process);
            int variable = i - 1;
            if (replaceType.equalsIgnoreCase("string")) {
                if (objects[variable] instanceof String) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else if (replaceType.equalsIgnoreCase("int")) {
                if (objects[variable] instanceof Integer) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else if (replaceType.equalsIgnoreCase("short")) {
                if (objects[variable] instanceof Short) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else if (replaceType.equalsIgnoreCase("float")) {
                if (objects[variable] instanceof Float) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else if (replaceType.equalsIgnoreCase("double")) {
                if (objects[variable] instanceof Double) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else if (replaceType.equalsIgnoreCase("long")) {
                if (objects[variable] instanceof Long) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else if (replaceType.equalsIgnoreCase("boolean")) {
                if (objects[variable] instanceof Boolean) {
                    result.append(objects[variable]).append(process.substring(1));
                } else {
                    result.append(process);
                    log.warning(
                            "The Variable to insert has another type than expected: " + replaceType + "->" + getVariableType(
                                    objects[variable]));
                }
            } else {
                result.append(process);
            }
        }
        return result.toString();
    }

    private static String getReplaceType(String in) {
        if (in.startsWith("s")) {
            return "string";
        } else if (in.startsWith("i")) {
            return "int";
        } else if (in.startsWith("S")) {
            return "short";
        } else if (in.startsWith("f")) {
            return "float";
        } else if (in.startsWith("d")) {
            return "double";
        } else if (in.startsWith("l")) {
            return "long";
        } else if (in.startsWith("b")) {
            return "boolean";
        } else {
            return "none";
        }
    }

    private static String getVariableType(Object in) {
        if (in instanceof String) {
            return "string";
        } else if (in instanceof Integer) {
            return "int";
        } else if (in instanceof Short) {
            return "short";
        } else if (in instanceof Float) {
            return "float";
        } else if (in instanceof Double) {
            return "double";
        } else if (in instanceof Long) {
            return "long";
        } else if (in instanceof Boolean) {
            return "boolean";
        } else {
            return "object";
        }
    }

    private static String[] getStringArray(List<String> list) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i == 0) {
                result = new StringBuilder(list.get(i));
            } else {
                result.append(",").append(list.get(i));
            }
        }
        return result.toString().split(",");
    }
}
