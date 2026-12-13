package org.treblereel.j2cl.plugin.config;

import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Gives {@code defines} values from the POM their JS type. Maven reads every value as text, and a
 * {@code "false"} string is truthy in JS, so a boolean {@code @define} set to false would still be on.
 * <ul>
 *   <li>{@code true} and {@code false} become booleans.</li>
 *   <li>Integers become numbers when {@code String(number)} gives the same text back, because J2CL
 *       reads a define in {@code System.getProperty} that way. So {@code 42} is a number, while
 *       {@code 1.0} and {@code 007} stay strings.</li>
 *   <li>A value in single or double quotes is the string inside them, as in the closure-compiler
 *       {@code --define} flag: {@code '42'} keeps a string define a string.</li>
 *   <li>Anything else stays a string.</li>
 * </ul>
 */
public final class DefineValues {

    /** At most 15 digits: every such integer is exact as a double. */
    private static final Pattern INTEGER = Pattern.compile("-?(0|[1-9][0-9]{0,14})");

    private DefineValues() {
    }

    public static Map<String, Object> typed(Map<String, Object> defines) {
        Map<String, Object> result = new TreeMap<>();
        defines.forEach((key, value) -> result.put(key, typed(value)));
        return result;
    }

    private static Object typed(Object value) {
        if (!(value instanceof String text)) {
            return value;
        }
        if (text.equals("true") || text.equals("false")) {
            return Boolean.valueOf(text);
        }
        if (INTEGER.matcher(text).matches() && !text.equals("-0")) {
            return Long.valueOf(text);
        }
        if (text.length() > 1) {
            char first = text.charAt(0);
            if ((first == '\'' || first == '"') && text.charAt(text.length() - 1) == first) {
                return text.substring(1, text.length() - 1);
            }
        }
        return text;
    }
}
