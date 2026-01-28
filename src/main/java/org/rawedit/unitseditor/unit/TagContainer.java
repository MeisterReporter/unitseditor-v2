package org.rawedit.unitseditor.unit;

public interface TagContainer {

    Object getTag(String tagName);

    <T> T getTag(String tagName, Class<T> type);

    void setTag(String tagName, Object value);
}
