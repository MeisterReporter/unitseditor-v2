package org.rawedit.unitseditor.settings;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.JsonSyntaxException;
import org.rawedit.logging.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public class PolymorphicTypeAdapter implements JsonSerializer<Object>, JsonDeserializer<Object> {

    private static final Logger log = Logger.getClientInstance();

    private static final String CLASS_FIELD = "class";
    private static final String CONTENT_FIELD = "content";
    private static final Gson DEFAULT_GSON = new Gson();

    // =============
    // Serializer ==
    // =============

    @Override
    public JsonElement serialize(Object src, Type typeOfSrc, JsonSerializationContext context) {
        if (src == null) {
            return null;
        }

        Class<?> type = src.getClass();

        if (JsonElement.class.isAssignableFrom(type) ||
                Number.class.isAssignableFrom(type) ||
                Enum.class.isAssignableFrom(type) ||
                type == String.class ||
                type == Boolean.class ||
                type.isPrimitive()) {
            return DEFAULT_GSON.toJsonTree(src);
        } else if (List.class.isAssignableFrom(type)) {
            // Serialize Lists
            JsonArray array = new JsonArray();
            for (Object item : (List<?>) src) {
                if (item == null) {
                    array.add((JsonElement) null);
                } else {
                    array.add(context.serialize(item, item.getClass()));
                }
            }
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty(CLASS_FIELD, src.getClass().getName());
            jsonObject.add(CONTENT_FIELD, array);
            return jsonObject;
        } else if (Map.class.isAssignableFrom(type)) {
            // Serialize Maps
            JsonObject object = new JsonObject();
            for (var entry : ((Map<?, ?>) src).entrySet()) {
                Object mapValue = entry.getValue();
                JsonElement mapElement = mapValue == null ? null : context.serialize(mapValue, mapValue.getClass());
                object.add(String.valueOf(entry.getKey()), mapElement);
            }
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty(CLASS_FIELD, src.getClass().getName());
            jsonObject.add(CONTENT_FIELD, object);
            return jsonObject;
        } else {
            // Serialize complex object
            JsonObject jsonObject = new JsonObject();
            jsonObject.addProperty(CLASS_FIELD, src.getClass().getName());
            JsonObject contentObject = new JsonObject();

            List<Field> fields = new ArrayList<>();
            for (Class<?> current = src.getClass(); current != null; current = current.getSuperclass()) {
                Collections.addAll(fields, current.getDeclaredFields());
            }

            for (Field field : fields) {
                int modifiers = field.getModifiers();
                if (Modifier.isPrivate(modifiers) || Modifier.isStatic(modifiers) || Modifier.isFinal(modifiers)) {
                    continue;
                }

                boolean wasAccessible = field.canAccess(src);
                try {
                    field.setAccessible(true);
                } catch (InaccessibleObjectException e) {
                    System.out.printf("Cannot access %s.%s%n", src.getClass().getName(), field.getName());
                    // Object cannot be made accessible, skip it
                    continue;
                }

                try {
                    Object value = field.get(src);
                    String name = field.getName();

                    JsonElement element = context.serialize(value);
                    contentObject.add(name, element);
                } catch (IllegalAccessException e) {
                    log.error(e);
                } finally {
                    field.setAccessible(wasAccessible);
                }
            }

            jsonObject.add(CONTENT_FIELD, contentObject);
            return jsonObject;
        }
    }

    // ===============
    // Deserializer ==
    // ===============

    @Override
    public Object deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
            throws JsonSyntaxException {
        if (!json.isJsonObject()) {
            return DEFAULT_GSON.fromJson(json, typeOfT);
        }

        JsonObject jsonObject = json.getAsJsonObject();
        if (!jsonObject.has(CLASS_FIELD) || !jsonObject.has(CONTENT_FIELD)) {
            return DEFAULT_GSON.fromJson(json, typeOfT);
        }

        try {
            String className = jsonObject.get(CLASS_FIELD).getAsString();
            Class<?> clazz = Class.forName(className);
            JsonElement contentElement = jsonObject.get(CONTENT_FIELD);

            if (List.class.isAssignableFrom(clazz)) {
                return deserializeList(contentElement.getAsJsonArray(), context);
            }

            if (Map.class.isAssignableFrom(clazz)) {
                return deserializeMap(contentElement.getAsJsonObject(), context);
            }

            Object instance = clazz.getDeclaredConstructor().newInstance();
            JsonObject content = contentElement.getAsJsonObject();

            List<Field> fields = new ArrayList<>();
            for (Class<?> current = clazz; current != null; current = current.getSuperclass()) {
                Collections.addAll(fields, current.getDeclaredFields());
            }

            for (Field field : fields) {
                int modifiers = field.getModifiers();
                if (Modifier.isPrivate(modifiers) || Modifier.isStatic(modifiers) || Modifier.isFinal(modifiers)) {
                    continue;
                }

                String fieldName = field.getName();
                if (!content.has(fieldName)) {
                    continue;
                }

                boolean wasAccessible = field.canAccess(instance);
                try {
                    field.setAccessible(true);
                } catch (InaccessibleObjectException e) {
                    System.out.printf("Cannot access %s.%s%n", className, fieldName);
                    continue;
                }

                try {
                    JsonElement element = content.get(fieldName);
                    Object value = context.deserialize(element, field.getType());
                    field.set(instance, value);
                } catch (IllegalAccessException e) {
                    log.error(e);
                } finally {
                    field.setAccessible(wasAccessible);
                }
            }

            return instance;
        } catch (ClassNotFoundException e) {
            throw new JsonSyntaxException("Class not found: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new JsonSyntaxException("Failed to deserialize: " + e.getMessage(), e);
        }
    }

    private List<?> deserializeList(JsonArray array, JsonDeserializationContext context) {
        List<Object> list = new ArrayList<>();
        for (JsonElement element : array) {
            if (element.isJsonNull()) {
                list.add(null);
            } else if (element.isJsonObject() && element.getAsJsonObject().has(CLASS_FIELD)) {
                list.add(deserialize(element, Object.class, context));
            } else {
                list.add(context.deserialize(element, Object.class));
            }
        }
        return list;
    }

    private Map<String, Object> deserializeMap(JsonObject jsonObject, JsonDeserializationContext context) {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        for (String key : jsonObject.keySet()) {
            JsonElement element = jsonObject.get(key);
            Object value;
            if (element.isJsonNull()) {
                value = null;
            } else if (element.isJsonObject() && element.getAsJsonObject().has(CLASS_FIELD)) {
                value = deserialize(element, Object.class, context);
            } else {
                value = context.deserialize(element, Object.class);
            }
            map.put(key, value);
        }
        return map;
    }
}
