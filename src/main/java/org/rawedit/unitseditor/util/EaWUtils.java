package org.rawedit.unitseditor.util;

import org.rawedit.logging.Logger;
import org.w3c.dom.Node;

import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringWriter;

public final class EaWUtils {

    private static final Logger log = Logger.getClientInstance();

    public static boolean yesNoToBoolean(String input) {
        return input.trim().equalsIgnoreCase("yes");
    }

    public static boolean trueFalseToBoolean(String input) {
        return input.trim().equalsIgnoreCase("true");
    }

    public static String booleanToYesNo(boolean input) {
        if (input) {
            return "Yes";
        } else {
            return "No";
        }
    }

    public static String booleanToTrueFalse(boolean input) {
        if (input) {
            return "True";
        } else {
            return "False";
        }
    }

    public static int getLineOfString(String src, String toFind) {
        String[] lines = src.split(System.lineSeparator());
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].contains(toFind)) {
                return i + 1;
            }
        }
        return -1;
    }

    public static String convertNodeToString(Node node) {
        try {
            StringWriter writer = new StringWriter();

            Transformer trans = TransformerFactory.newInstance().newTransformer();
            trans.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            trans.setOutputProperty(OutputKeys.INDENT, "yes");
            trans.transform(new DOMSource(node), new StreamResult(writer));

            return writer.toString();
        } catch (TransformerException te) {
            log.error(te);
        }

        return "";
    }
}
