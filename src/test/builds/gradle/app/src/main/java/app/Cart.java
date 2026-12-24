package app;

import model.Item;

public class Cart {
    public int weight(Item item) {
        return item.weight() * 2;
    }
}
