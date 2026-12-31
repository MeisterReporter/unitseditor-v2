package org.rawedit.unitseditor.docs.core;

import org.rawedit.logging.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class TypeMapper {

    private static final Logger log = Logger.getClientInstance();

    /**
     * Type mapping loaded from type-mappings.xml
     */
    private final Map<String, String> functionReturnTypes = new HashMap<>();
    private final Map<String, Map<String, String>> methodReturnTypes = new HashMap<>();

    /**
     * Constructor
     *
     * @param pathToFile Path to type-mappings.xml without leading '/'
     */
    public TypeMapper(String pathToFile) {
        // Read as a stream: inside a packaged JAR the resource is not a file
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(pathToFile)) {
            if (stream == null) throw new FileNotFoundException("Missing resource " + pathToFile);
            load(stream);
        } catch (Exception e) {
            log.error(e);
        }
    }

    /**
     * Load type mappings from XML
     */
    public void load(InputStream xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(xml);

        // Load functions
        NodeList functions = doc.getElementsByTagName("function");
        for (int i = 0; i < functions.getLength(); i++) {
            Element func = (Element) functions.item(i);
            String name = func.getAttribute("name");
            String returns = func.getAttribute("returns");
            if (!returns.isEmpty()) {
                functionReturnTypes.put(name, returns);
            }
        }

        // Load methods
        NodeList methods = doc.getElementsByTagName("method");
        for (int i = 0; i < methods.getLength(); i++) {
            Element method = (Element) methods.item(i);
            String className = method.getAttribute("class");
            String methodName = method.getAttribute("name");
            String returns = method.getAttribute("returns");

            if (returns.isEmpty()) continue;
            methodReturnTypes
                    .computeIfAbsent(className, k -> new HashMap<>())
                    .put(methodName, returns);
        }
    }

    // ---------
    // Getter --
    // ---------

    public String getFunctionReturnType(String functionName) {
        return functionReturnTypes.get(functionName);
    }

    public Map<String, String> getMethodTypes(String className) {
        return methodReturnTypes.get(className);
    }

}
