package org.rawedit.unitseditor.util;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public final class DOMUtil {

    private DOMUtil() {
        throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
    }

    public static Element renameElement(Document doc, Element oldElement, String newTagName) {
        Element newElement = doc.createElement(newTagName);

        // Copy attributes
        if (oldElement.hasAttributes()) {
            for (int i = 0; i < oldElement.getAttributes().getLength(); i++) {
                Node attr = oldElement.getAttributes().item(i);
                newElement.setAttribute(attr.getNodeName(), attr.getNodeValue());
            }
        }

        // Move all children
        while (oldElement.hasChildNodes()) {
            Node child = oldElement.getFirstChild();
            oldElement.removeChild(child);
            newElement.appendChild(child);
        }

        // Replace in parent
        Node parent = oldElement.getParentNode();
        if (parent != null) {
            parent.replaceChild(newElement, oldElement);
        }

        return newElement;
    }

}
