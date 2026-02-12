package org.rawedit.unitseditor.data;

public class PropertyChange<P, V> {

    private final String iconPath;
    private final P property;
    private final V value;

    private PropertyChange(String iconPath, P property, V value) {
        this.iconPath = iconPath;
        this.property = property;
        this.value = value;
    }

    public static <P, V> PropertyChange<P, V> of(String iconPath, P property, V value) {
        return new PropertyChange<>(iconPath, property, value);
    }

    public static <P, V> PropertyChange<P, V> of(P property, V value) {
        return new PropertyChange<>(null, property, value);
    }

    public String getIconPath() {
        return iconPath;
    }

    public P getProperty() {
        return property;
    }

    public V getValue() {
        return value;
    }
}
