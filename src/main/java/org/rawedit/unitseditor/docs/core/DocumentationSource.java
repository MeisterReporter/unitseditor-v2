package org.rawedit.unitseditor.docs.core;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.util.StringUtil;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads documentation entries from an external XML file with structure:
 * <p>
 * {@code <docs><entry for="Name" type="optionalType">text</entry></docs>}
 */
public class DocumentationSource {

    private static final Logger log = Logger.getClientInstance();

    private final File xmlFile;

    public DocumentationSource(File xmlFile) {
        this.xmlFile = xmlFile;
    }

    public List<DocumentationEntry> loadEntries() {
        List<DocumentationEntry> out = new ArrayList<>();
        if (xmlFile == null || !xmlFile.exists()) return out;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            DocumentBuilder b = f.newDocumentBuilder();
            Document doc = b.parse(xmlFile);
            NodeList entries = doc.getElementsByTagName("entry");
            for (int i = 0; i < entries.getLength(); i++) {
                Element e = (Element) entries.item(i);
                String forAttr = e.getAttribute("for");
                String type = e.hasAttribute("type") ? e.getAttribute("type") : null;
                String text = e.getTextContent();
                boolean caseSensitive = true;
                if (e.hasAttribute("caseSensitive")) {
                    String caseSensitiveAttr = e.getAttribute("caseSensitive");
                    caseSensitive = Boolean.parseBoolean(caseSensitiveAttr);
                }
                // Cleanup text
                text = text.trim();
                StringBuilder cleanedText = new StringBuilder();
                // Note: Do not use System.lineSeparator().
                //       That fiddles with the Markdown interpreter and causes render artifacts in the web view.
                for (String line : text.split("\n")) {
                    String newLine = line;
                    int count = 0;
                    // Remove 2 leading tabs
                    while (line.startsWith("\t") && count < 2) {
                        newLine = newLine.substring(1);
                        count++;
                    }
                    // If no tabs got removed, remove up to 8 leading spaces
                    if (count == 0) {
                        while (line.startsWith(" ") && count < 8) {
                            newLine = newLine.substring(1);
                            count++;
                        }
                    }
                    cleanedText.append(StringUtil.stripUnknownCharacters(newLine)).append("\n");
                }
                if (!cleanedText.isEmpty())
                    cleanedText.setLength(cleanedText.length() - 1);
                text = cleanedText.toString();
                // Add Entry
                out.add(new DocumentationEntry(caseSensitive ? forAttr : forAttr.toLowerCase(), type, text, xmlFile, -1,
                        caseSensitive));
            }
        } catch (Exception ex) {
            log.error(ex);
        }
        return out;
    }
}

