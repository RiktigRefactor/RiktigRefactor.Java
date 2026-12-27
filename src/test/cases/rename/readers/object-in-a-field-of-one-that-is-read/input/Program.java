public class Program {
    static class Item {
        int /*|*/total = 3;
    }

    static class Order {
        Item item = new Item();
    }

    public static void main(String[] args) throws Exception {
        int length = 0;
        for (var field : Order.class.getDeclaredFields()) {
            for (var inner : field.getType().getDeclaredFields()) {
                length += inner.getName().length();
            }
        }
        if (length != 5) {
            throw new AssertionError(length);
        }
    }
}
