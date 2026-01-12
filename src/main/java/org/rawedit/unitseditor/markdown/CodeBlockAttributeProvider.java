package org.rawedit.unitseditor.markdown;

import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.renderer.html.AttributeProvider;

import java.util.Map;

public class CodeBlockAttributeProvider implements AttributeProvider {

    @Override
    public void setAttributes(Node node, String tagName, Map<String, String> attributes) {
        if (node instanceof FencedCodeBlock code) {
            String language = code.getInfo();
            if (language != null && !language.isEmpty()) {
                String lang = language.split("\\s+")[0];
                attributes.put("class", "language-" + lang);
            }
        }
    }
}
