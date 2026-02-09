package org.rawedit.unitseditor.data;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;

public class SeparatedList<E> extends ArrayList<E> {

    private final String delimiter;

    public SeparatedList(int initialCapacity, String delimiter) {
        super(initialCapacity);
        this.delimiter = delimiter;
    }

    public SeparatedList(String delimiter) {
        this.delimiter = delimiter;
    }

    public SeparatedList(@NotNull Collection<? extends E> c, String delimiter) {
        super(c);
        this.delimiter = delimiter;
    }

    public String getDelimiter() {
        return delimiter;
    }

    @Override
    public boolean equals(Object o) {
        return super.equals(o);
    }

    @Override
    public String toString() {
        Iterator<E> it = iterator();
        if (!it.hasNext())
            return "[]";

        StringBuilder sb = new StringBuilder();
        sb.append('[');
        for (E e : this) {
            sb.append(e == this ? "(this Collection)" : e);
            sb.append(this.delimiter).append(' ');
        }
        sb.append(']');

        return sb.toString();
    }
}
