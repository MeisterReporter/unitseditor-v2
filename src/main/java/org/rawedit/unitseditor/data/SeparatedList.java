package org.rawedit.unitseditor.data;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;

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
}
