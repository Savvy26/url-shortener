package com.shortener.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Base62EncoderTest {

    @Test
    void encodesZeroAsFirstAlphabetCharacter() {
        assertEquals("0", Base62Encoder.encode(0));
    }

    @Test
    void encodesSmallNumbers() {
        assertEquals("1", Base62Encoder.encode(1));
        assertEquals("9", Base62Encoder.encode(9));
        assertEquals("a", Base62Encoder.encode(10));
        assertEquals("z", Base62Encoder.encode(35));
        assertEquals("A", Base62Encoder.encode(36));
        assertEquals("Z", Base62Encoder.encode(61));
    }

    @Test
    void encodesValuesRequiringMultipleDigits() {
        assertEquals("10", Base62Encoder.encode(62));
        assertEquals("11", Base62Encoder.encode(63));
    }

    @Test
    void decodeIsInverseOfEncode() {
        long[] values = {0, 1, 61, 62, 12345, 999999999L, Long.MAX_VALUE / 2};
        for (long value : values) {
            String encoded = Base62Encoder.encode(value);
            assertEquals(value, Base62Encoder.decode(encoded),
                    "round-trip failed for value " + value);
        }
    }

    @Test
    void rejectsNegativeValues() {
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.encode(-1));
    }

    @Test
    void rejectsNullOrEmptyCodeOnDecode() {
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.decode(null));
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.decode(""));
    }

    @Test
    void rejectsInvalidCharacterOnDecode() {
        assertThrows(IllegalArgumentException.class, () -> Base62Encoder.decode("abc!"));
    }

    @Test
    void shortCodesStayShortForRealisticIds() {
        // A million rows should still encode to a handful of characters - this is the
        // whole point of Base62 over, say, hex.
        String encoded = Base62Encoder.encode(1_000_000);
        assertTrue(encoded.length() <= 5, "expected a short code, got: " + encoded);
    }
}
