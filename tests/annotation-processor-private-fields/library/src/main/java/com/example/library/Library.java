package com.example.library;

/**
 * The jar has all three fields; its Turbine header, the J2CL view of the class, has no {@code file}. A processor
 * must see the header: there {@code file} does not exist, and code generated for it would not compile.
 */
public class Library {
    private String name;
    private int count;

    @GwtIncompatible
    private java.io.File file;

    public String getName() {
        return name;
    }

    public int getCount() {
        return count;
    }
}
