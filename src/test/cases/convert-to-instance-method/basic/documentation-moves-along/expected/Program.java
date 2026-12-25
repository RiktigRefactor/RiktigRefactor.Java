public class Program {
    static class Item {
        int price = 3;

        /**
         * The price of many.
         *
         * @param quantity how many
         */
        int priceOf(int quantity) {
            return this.price * quantity;
        }
    }

    /** Runs. */
    public static void main(String[] args) {
        if (new Item().priceOf(2) != 6) {
            throw new AssertionError();
        }
    }
}
