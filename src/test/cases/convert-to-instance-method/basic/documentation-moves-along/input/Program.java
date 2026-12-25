public class Program {
    static class Item {
        int price = 3;
    }

    /**
     * The price of many.
     *
     * @param quantity how many
     */
    static int /*|*/priceOf(Item item, int quantity) {
        return item.price * quantity;
    }

    /** Runs. */
    public static void main(String[] args) {
        if (priceOf(new Item(), 2) != 6) {
            throw new AssertionError();
        }
    }
}
