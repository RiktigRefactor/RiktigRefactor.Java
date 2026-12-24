package app;

public class PriceTest {

    public static void main(String[] args) {
        if (Price.total(2) != 6 || Price.each() != 3) {
            throw new AssertionError();
        }
    }
}
