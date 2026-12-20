package com.example.app;

import com.google.j2cl.junit.apt.J2clTestInput;
import org.junit.Assert;
import org.junit.Test;

@J2clTestInput(PrivateFieldsTest.class)
public class PrivateFieldsTest {

    @Test
    public void reactorModule() {
        Assert.assertEquals("count,name,visible", Listed_Fields.of("com.example.model.Model"));
    }

    @Test
    public void jarDependency() {
        Assert.assertEquals("deferredDeltas,firingDepth,map", Listed_Fields.of("org.gwtproject.event.shared.SimpleEventBus"));
    }

    /**
     * The processor sees the J2CL view of a jar class: its private fields, but not the {@code @GwtIncompatible}
     * one. With the jar next to its header on the Turbine classpath, the processor got whichever copy came first.
     */
    @Test
    public void jarDependencyWithoutGwtIncompatibleMembers() {
        Assert.assertEquals("count,name", Listed_Fields.of("com.example.library.Library"));
    }
}
