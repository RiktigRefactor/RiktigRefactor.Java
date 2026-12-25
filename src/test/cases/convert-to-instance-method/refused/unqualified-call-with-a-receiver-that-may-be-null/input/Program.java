public class Program {
    static class Item {}

    static int /*|*/priceOf(Item item) {
        return item == null ? 0 : 1;
    }

    static int priceOfNothing(Item item) {
        return priceOf(item);
    }

    public static void main(String[] args) {
        if (priceOfNothing(null) != 0) {
            throw new AssertionError();
        }
    }
}
