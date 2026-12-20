package org.treblereel.j2cl.plugin.config;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DefineValuesTest {

    private static Object convert(Object value) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("x", value);
        return DefineValues.typed(raw).get("x");
    }

    @Test
    void booleansBecomeBooleans() {
        // "false" as a string is truthy in JS: a debug branch guarded by the define would be kept.
        assertEquals(Boolean.FALSE, convert("false"));
        assertEquals(Boolean.TRUE, convert("true"));
    }

    @Test
    void integersBecomeNumbers() {
        assertEquals(42L, convert("42"));
        assertEquals(-7L, convert("-7"));
        assertEquals(0L, convert("0"));
    }

    @Test
    void valuesThatWouldChangeAsNumbersStayStrings() {
        // J2CL reads defines through String(value): "1.0" would come back as "1", "007" as "7".
        assertEquals("1.0", convert("1.0"));
        assertEquals("007", convert("007"));
        assertEquals("1e3", convert("1e3"));
        assertEquals("1234567890123456789", convert("1234567890123456789"));
        assertEquals("+1", convert("+1"));
    }

    @Test
    void otherTextStaysAString() {
        assertEquals("fr", convert("fr"));
        assertEquals("TRUE", convert("TRUE"));
        assertEquals("", convert(""));
    }

    @Test
    void quotesForceAString() {
        assertEquals("false", convert("'false'"));
        assertEquals("42", convert("\"42\""));
        assertEquals("'", convert("'"));
    }

    @Test
    void nonStringValuesAreKept() {
        assertEquals(Boolean.TRUE, convert(Boolean.TRUE));
        assertEquals(3, convert(3));
    }

    @Test
    void keepsOrderAndAllEntries() {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("b", "true");
        raw.put("a", "x");
        assertEquals(Map.of("a", "x", "b", true), DefineValues.typed(raw));
    }
}
