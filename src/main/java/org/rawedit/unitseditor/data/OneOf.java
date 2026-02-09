package org.rawedit.unitseditor.data;

public class OneOf<A, B> {

    private final A a;
    private final B b;

    private OneOf(A a, B b) {
        this.a = a;
        this.b = b;
    }

    public static <A, B> OneOf<A, B> a(A a) {
        return new OneOf<>(a, null);
    }

    public static <A, B> OneOf<A, B> b(B b) {
        return new OneOf<>(null, b);
    }

    public A getA() {
        return a;
    }

    public boolean hasA() {
        return a != null;
    }

    public B getB() {
        return b;
    }

    public boolean hasB() {
        return b != null;
    }
}
