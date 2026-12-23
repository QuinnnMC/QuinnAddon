package net.minecraft.util;

/**
 * Compatibility implementation for mods compiled against Minecraft versions
 * where net.minecraft.util.Tuple existed.
 *
 * Minecraft 26.2 removed this class. This small compatibility type keeps
 * older addon/module bytecode from failing during reflective class loading.
 */
public class Tuple<A, B> {
    private A a;
    private B b;

    public Tuple(A a, B b) {
        this.a = a;
        this.b = b;
    }

    public A getA() {
        return a;
    }

    public void setA(A a) {
        this.a = a;
    }

    public B getB() {
        return b;
    }

    public void setB(B b) {
        this.b = b;
    }
}
