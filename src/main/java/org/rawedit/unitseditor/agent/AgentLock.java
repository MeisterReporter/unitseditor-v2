package org.rawedit.unitseditor.agent;

import javafx.scene.Node;
import javafx.scene.control.PasswordField;

/**
 * Marks parts of the interface that agents may neither read nor use: secrets, the terminal, and the questions by which
 * the user decides what an assistant may do.
 */
public final class AgentLock {

    private static final String KEY = "ue-agent-lock";

    private AgentLock() {
    }

    public static <T extends Node> T lock(T node) {
        node.getProperties().put(KEY, true);
        return node;
    }

    /** Whether the node itself is locked. */
    static boolean isLock(Node node) {
        return node instanceof PasswordField || node.hasProperties() && node.getProperties().containsKey(KEY);
    }

    /** Whether the node or one it is in is locked. */
    static boolean isLocked(Node node) {
        for (Node n = node; n != null; n = n.getParent()) if (isLock(n)) return true;
        return false;
    }
}
