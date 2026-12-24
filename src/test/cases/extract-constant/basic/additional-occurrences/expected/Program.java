public class Program {
    static final int UNIT = 25;

    static class Order {
        static int price(int count) {
            return count * UNIT;
        }
    }

    static int shipping = 25;

    public static void main(String[] args) {
        check(Order.price(2) == 50);
        check(shipping == UNIT);
        check(Order.price(1) == UNIT);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
