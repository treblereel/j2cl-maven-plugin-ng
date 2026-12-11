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
}
