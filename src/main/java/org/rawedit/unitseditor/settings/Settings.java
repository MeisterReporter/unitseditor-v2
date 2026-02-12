package org.rawedit.unitseditor.settings;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class Settings {

    public static boolean SAVE_ON_CHANGE = false;

    protected final String path;
    protected final Map<String, Object> properties;
    protected final Gson gson;

    public Settings(String path) {
        this.path = path;
        properties = new SettingsMap<>();
        toDefaults();
        this.gson = new Gson().newBuilder()
                .setPrettyPrinting()
                .registerTypeHierarchyAdapter(Object.class, new PolymorphicTypeAdapter())
                .create();
    }

    protected abstract void toDefaults();

    public static <T extends Settings> T load(Class<T> clazz) {
        T settings = getDefaultObject(clazz);
        File f = new File(settings.path);
        if (f.exists()) {
            try {
                String content = FileUtils.readFileToString(f, StandardCharsets.UTF_8);
                Map<String, Object> loaded = settings.gson.fromJson(
                        content,
                        new TypeToken<Map<String, Object>>() {
                        }.getType()
                );
                settings.properties.putAll(loaded);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        } else {
            settings.save();
        }
        return settings;
    }

    @SuppressWarnings("unused")
    public void save() {
        try {
            File f = new File(path);
            boolean b = f.getParentFile().mkdirs();
            String json = gson.toJson(properties);
            FileUtils.write(f, json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void reset() {
        properties.clear();
        toDefaults();
        if (SAVE_ON_CHANGE) {
            save();
        }
    }

    // ---------
    // Setter --
    // ---------

    public <T> void set(String key, T value) {
        Object v = value;
        if (value.getClass().isEnum()) {
            v = ((Enum<?>) value).name();
        }
        properties.put(key, v);
        if (SAVE_ON_CHANGE) {
            save();
        }
    }

    // ---------
    // Getter --
    // ---------

    public <T> T get(String key, Class<T> clazz) {
        // If the property is not set, try to get the default value and set it
        // Useful if the settings got changed between program versions
        if (!has(key)) {
            Settings settings = getDefaultObject(getClass());
            Object obj = settings.get(key);
            if (obj == null) return null;
            if (clazz.isInstance(obj)) {
                properties.put(key, obj);
                return clazz.cast(obj);
            }
            if (settings.has(key)) {
                throw new IllegalArgumentException("Property " + key + " is not of type " + clazz.getName());
            } else {
                throw new IllegalArgumentException(
                        "Property " + key + " does not exist in " + getClass().getSimpleName());
            }
        }
        // Otherwise get the value from the properties map as normal
        Object obj = properties.get(key);
        if (obj == null) return null;

        // Try to cast the object directly
        if (clazz.isInstance(obj)) {
            return clazz.cast(obj);
        }

        // Try to deserialize the object using Gson
        try {
            return gson.fromJson(gson.toJsonTree(obj), clazz);
        } catch (Exception e) {
            throw new IllegalArgumentException("Property " + key + " is not of type " + clazz.getName(), e);
        }
    }

    public Object get(String key) {
        return get(key, Object.class);
    }

    public boolean getBool(String key) {
        return get(key, Boolean.class);
    }

    public int getInt(String key) {
        return get(key, Number.class).intValue();
    }

    public long getLong(String key) {
        return get(key, Number.class).longValue();
    }

    public float getFloat(String key) {
        return get(key, Number.class).floatValue();
    }

    public double getDouble(String key) {
        return get(key, Number.class).doubleValue();
    }

    public String getString(String key) {
        return get(key, String.class);
    }

    @SuppressWarnings("unchecked")
    public <E> List<E> getList(String key, Class<E> elementClass) {
        Object obj = properties.get(key);
        if (obj == null) return new ArrayList<>();

        List<?> list = obj instanceof List ? (List<?>) obj : new ArrayList<>();
        List<E> typedList;
        try {
            typedList = (List<E>) list.getClass().getConstructor().newInstance();
        } catch (Exception e) {
            typedList = new ArrayList<>();
        }

        for (Object o : list) {
            if (elementClass.isInstance(o)) {
                typedList.add(elementClass.cast(o));
            } else {
                throw new IllegalArgumentException(
                        "Element in list " + key + " is not of type " + elementClass.getName());
            }
        }
        return typedList;
    }

    @SuppressWarnings("unchecked")
    public <K, V> Map<K, V> getMap(String key, Class<K> keyClass, Class<V> valueClass) {
        Object obj = properties.get(key);
        if (obj == null) return new HashMap<>();

        Map<?, ?> map = obj instanceof Map ? (Map<?, ?>) obj : new HashMap<>();
        Map<K, V> typedMap;
        try {
            typedMap = (Map<K, V>) map.getClass().getConstructor().newInstance();
        } catch (Exception e) {
            typedMap = new HashMap<>();
        }

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object k = entry.getKey();
            Object v = entry.getValue();
            if (!keyClass.isInstance(k)) {
                throw new IllegalArgumentException(
                        "Key in map " + key + " is not of type " + keyClass.getName());
            }
            if (!valueClass.isInstance(v) && v != null) {
                throw new IllegalArgumentException(
                        "Value in map " + key + " is not of type " + valueClass.getName());
            }
            typedMap.put(keyClass.cast(k), valueClass.cast(v));
        }
        return typedMap;
    }

    public <E extends Enum<?>> E getEnum(String key, Class<E> enumClass) {
        String value = getString(key);
        for (E constant : enumClass.getEnumConstants()) {
            if (constant.name().equals(value)) {
                return constant;
            }
        }
        throw new IllegalArgumentException(
                "Value " + value + " is not a valid enum constant for " + enumClass.getName()
        );
    }

    public boolean has(String key) {
        return properties.containsKey(key);
    }

    public boolean isDefault(String key) {
        if (!has(key)) return false;
        Object currentValue = get(key);
        Settings defaultSettings = getDefaultObject(getClass());
        Object defaultValue = defaultSettings.get(key);
        return currentValue.equals(defaultValue);
    }

    public boolean shouldBeSaved() {
        Settings diskSettings = load(this.getClass());
        return !this.properties.equals(diskSettings.properties);
    }

    // ------------------
    // Private Helpers --
    // ------------------

    private static <T> T getDefaultObject(Class<T> clazz) {
        T defaultSettings;
        try {
            defaultSettings = clazz.getConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException |
                 NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
        return defaultSettings;
    }

    // ==============
    // Inner Class ==
    // ==============

    public static class SettingsMap<K, V> extends HashMap<K, V> {

        @Override
        public V put(K key, V value) {
            if (value != null && !isInstantiable(value.getClass())) {
                throw new IllegalArgumentException("Value of class %s cannot be instantiated with default constructor."
                        .formatted(value.getClass().getName()));
            }
            return super.put(key, value);
        }

        @Override
        public void putAll(Map<? extends K, ? extends V> m) {
            for (K key : m.keySet()) {
                V value = m.get(key);
                if (value != null && !isInstantiable(value.getClass())) {
                    throw new IllegalArgumentException(
                            "Value at key %s of class %s cannot be instantiated with default constructor."
                                    .formatted(key.toString(), value.getClass().getName()));
                }
            }
            super.putAll(m);
        }

        private boolean isInstantiable(Class<?> clazz) {
            if (Number.class.isAssignableFrom(clazz) || Boolean.class.isAssignableFrom(clazz) ||
                    Character.class.isAssignableFrom(clazz) || String.class.isAssignableFrom(clazz)) {
                return true;
            }
            int modifiers = clazz.getModifiers();

            if (Modifier.isAbstract(modifiers) || clazz.isInterface() || clazz.isPrimitive()) {
                return false;
            }

            if (clazz.isAnonymousClass() || clazz.isLocalClass()) {
                return false;
            }

            try {
                clazz.getConstructor();
                return true;
            } catch (NoSuchMethodException e) {
                return false;
            }
        }
    }
}
