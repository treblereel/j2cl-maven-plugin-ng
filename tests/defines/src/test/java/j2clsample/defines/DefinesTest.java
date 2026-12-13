package j2clsample.defines;

import com.google.j2cl.junit.apt.J2clTestInput;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

@J2clTestInput(DefinesTest.class)
public class DefinesTest {

    @Test
    public void falseIsABoolean() {
        assertFalse(Defines.debugBranchTaken());
    }

    @Test
    public void integerIsANumber() {
        assertEquals("number", Defines.retriesType());
        assertEquals(43, Defines.retriesPlusOne(), 0);
    }

    @Test
    public void quotedValueStaysAString() {
        assertEquals("string", Defines.labelType());
    }

    @Test
    public void javaSeesTheTextFromThePom() {
        assertEquals("false", System.getProperty("app.debug"));
        assertEquals("42", System.getProperty("app.retries"));
        assertEquals("1.0", System.getProperty("app.version"));
        assertEquals("42", System.getProperty("app.label"));
    }
}
