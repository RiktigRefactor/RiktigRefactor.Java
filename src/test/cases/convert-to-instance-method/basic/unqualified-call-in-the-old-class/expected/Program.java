public class Program {

    public static void main(String[] args) {
        Item item = new Item();
        if (item.priceOf(2) != 6 || new Item().priceOf(1) + 1 != 4) {
            throw new AssertionError();
        }
    }
}
