package com.protectyou.claims.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

/** Exercises the package-private upload guards via reflection to avoid widening their visibility. */
class DocumentSafetyTest {
    private static Object call(String name, Class<?>[] types, Object... args) throws Exception {
        Class<?> c = Class.forName("com.protectyou.claims.service.DocumentService");
        Method m = c.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(null, args);
    }

    @Test
    void sanitizeStripsPathsAndOddCharacters() throws Exception {
        assertEquals("passwd", call("sanitize", new Class<?>[]{String.class}, "../../etc/passwd"));
        assertEquals("a_b_.pdf", call("sanitize", new Class<?>[]{String.class}, "a<b>.pdf").toString().replace("__", "_"));
        assertEquals("document", call("sanitize", new Class<?>[]{String.class}, ".."));
    }

    @Test
    void magicBytesMustMatchDeclaredType() throws Exception {
        Class<?>[] t = {String.class, byte[].class};
        assertEquals(true, call("matchesMagic", t, "application/pdf", "%PDF-1.7".getBytes()));
        assertEquals(false, call("matchesMagic", t, "application/pdf", "MZ......".getBytes()));
        assertEquals(true, call("matchesMagic", t, "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0}));
    }
}
