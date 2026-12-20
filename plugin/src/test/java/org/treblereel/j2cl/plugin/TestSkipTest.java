package org.treblereel.j2cl.plugin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Both flags skip the whole goal. The mojo has no project or configuration here, so anything past the check
 * would throw.
 */
class TestSkipTest {

    @Test
    void skipTestsSkipsCompilationToo() {
        TestJ2clPluginMojo mojo = new TestJ2clPluginMojo();
        mojo.skipTests = true;
        assertDoesNotThrow(mojo::execute);
    }

    @Test
    void mavenTestSkipSkipsEverything() {
        TestJ2clPluginMojo mojo = new TestJ2clPluginMojo();
        mojo.skip = true;
        assertDoesNotThrow(mojo::execute);
    }
}
