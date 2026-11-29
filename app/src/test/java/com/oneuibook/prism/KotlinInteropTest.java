package com.oneuibook.prism;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Plain JVM test (no Robolectric): Java test code calling a Kotlin object from the app module. */
public class KotlinInteropTest {
    @Test public void javaCallsKotlinObject() {
        assertEquals("a · b", KotlinInterop.joinLabels("a", null, "  ", " b "));
        assertEquals("", KotlinInterop.joinLabels());
    }
}
