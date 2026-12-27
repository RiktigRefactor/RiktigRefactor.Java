public class Program {
    static class /*|*/Item {
        int price = 3;
    }

    public static void main(String[] args) {
        System.setProperty("shop.title", "Item");
        if (!System.getProperty("shop.title").equals("Item") || new Item().price != 3) {
            throw new AssertionError();
        }
    }
}
