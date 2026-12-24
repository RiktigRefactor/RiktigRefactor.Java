package shop;

import library.Price;

public class Shop {
    public static void main(String[] args) {
        if (Price.two() != 6) {
            throw new AssertionError();
        }
    }
}
