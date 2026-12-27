public class Program {
    static class /*|*/Item {
        int price = 3;
    }

    public static void main(String[] args) {
        System.out.println("See Program$Item.");
        System.out.printf("%s: %d%n", "Program.Item", new Item().price);
        String text = String.valueOf(new Item().price);
        if ("Program$Item".equals(text) || new Item().price != 3) {
            throw new IllegalStateException("Program$Item has another text: " + text);
        }
    }
}
