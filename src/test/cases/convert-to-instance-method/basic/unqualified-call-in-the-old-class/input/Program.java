public class Program {
    static int /*|*/priceOf(Item item, int quantity) {
        return item.price * quantity;
    }

    public static void main(String[] args) {
        Item item = new Item();
        if (priceOf(item, 2) != 6 || priceOf(new Item(), 1) + 1 != 4) {
            throw new AssertionError();
        }
    }
}
