package org.rawedit.unitseditor.error.problems;

import java.util.Arrays;

public class DisplayableProblem {

    public enum Type {
        INFO,
        WARNING,
        PROBLEM,
        CRITICAL
    }

    private Type type = null;
    private String message = "";
    private String tag = "$none$";
    private String phase = "";
    private Object cause = null;

    public DisplayableProblem() {
    }

    public DisplayableProblem(String type, String message) {
        this.setType(type);
        this.setMessage(message);
    }

    public DisplayableProblem(Type type, String message) {
        this.setType(type);
        this.setMessage(message);
    }

    public DisplayableProblem(String type, String message, String tag) {
        this.setType(type);
        this.setMessage(message);
        this.setTag(tag);
    }

    public DisplayableProblem(Type type, String message, String tag) {
        this.setType(type);
        this.setMessage(message);
        this.setTag(tag);
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public void setType(String type) {
        this.type = Arrays.stream(Type.values()).filter(t -> t.name().equalsIgnoreCase(type)).findFirst().orElse(null);
    }

    public void setType(Type type) {
        this.type = type;
    }

    public String getText() {
        return this.message;
    }

    public String getTag() {
        return tag;
    }

    public void setTag(String tag) {
        this.tag = tag;
    }

    public Type getType() {
        return type;
    }

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }

    public Object getCause() {
        return cause;
    }

    public void setCause(Object cause) {
        this.cause = cause;
    }

    /**
     * Equals compares the tag of the DisplayableProblem
     */
    @Override
    public boolean equals(Object obj) {
        if (obj instanceof DisplayableProblem pb) {
            return this.tag.equals(pb.getTag());
        } else {
            return false;
        }
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        builder.append(getClass().getSimpleName()).append(":").append("\n");
        if (type != null) builder.append("A Problem of type %s occurred".formatted(type)).append("\n");
        builder.append(message);
        return builder.toString();
    }
}
