package app;

public class PriceTest {
    static int /*|*/total(int quantity) {
        return quantity * 3;
    }

    public static void main(String[] args) {
        if (total(2) != 6 || Price.each() != 3) {
            throw new AssertionError();
        }
    }
}
