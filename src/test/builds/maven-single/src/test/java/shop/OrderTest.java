package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class OrderTest {
    @Test
    void multiplies() {
        assertEquals(expected(), new Order(3).total(2));
    }

    private static int expected() {
        return 6;
    }
}
