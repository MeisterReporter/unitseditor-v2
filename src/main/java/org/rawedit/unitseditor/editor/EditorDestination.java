package org.rawedit.unitseditor.editor;

public class EditorDestination<T> {

    private final T destination;

    private EditorDestination(T destination) {
        this.destination = destination;
    }

    public static <E> EditorDestination<E> of(E destination) {
        return new EditorDestination<>(destination);
    }

    public boolean is(Class<?> clazz) {
        return clazz.isAssignableFrom(destination.getClass());
    }

    public T get() {
        return destination;
    }
}
