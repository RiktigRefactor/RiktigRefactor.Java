public class Program {
    static class Order {
        static int price(int count) {
            return count * /*[*/25/*]*/;
        }
    }

    static int shipping = 25;

    public static void main(String[] args) {
        check(Order.price(2) == 50);
        check(shipping == /*additionalOccurrences:[*/25/*additionalOccurrences:]*/);
        check(Order.price(1) == /*additionalOccurrences:[*/25/*additionalOccurrences:]*/);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
