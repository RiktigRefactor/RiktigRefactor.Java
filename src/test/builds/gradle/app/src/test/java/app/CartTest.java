package app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import model.Item;
import org.junit.jupiter.api.Test;

class CartTest {
    @Test
    void doubles() {
        assertEquals(4, new Cart().weight(new Item()));
    }
}
