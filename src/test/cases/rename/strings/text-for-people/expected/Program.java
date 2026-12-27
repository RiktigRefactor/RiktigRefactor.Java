public class Program {
    static class Product {
        int price = 3;
    }

    public static void main(String[] args) {
        System.out.println("See Program$Item.");
        System.out.printf("%s: %d%n", "Program.Item", new Product().price);
        String text = String.valueOf(new Product().price);
        if ("Program$Item".equals(text) || new Product().price != 3) {
            throw new IllegalStateException("Program$Item has another text: " + text);
        }
    }
}
