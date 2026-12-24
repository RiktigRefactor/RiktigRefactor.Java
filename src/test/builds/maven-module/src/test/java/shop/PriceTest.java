package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PriceTest {
    @Test
    void doubles() {
        assertEquals(4, Price.doubled(2));
    }
}
