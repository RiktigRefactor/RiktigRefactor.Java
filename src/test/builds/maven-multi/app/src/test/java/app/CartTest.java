package app;

import static org.junit.jupiter.api.Assertions.assertEquals;

import model.Item;
import org.junit.jupiter.api.Test;

class CartTest {
    @Test
    void doubles() {
        Item heavy = new Item() {
            @Override
            public int weight() {
                return 5;
            }
        };
        assertEquals(10, new Cart().weight(heavy));
    }
}
