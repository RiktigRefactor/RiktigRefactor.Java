public class Program {
    static class Price {
        public String toString(int /*|*/width) {
            return "padded " + width;
        }
    }

    public static void main(String[] args) {
        Price price = new Price();
        if (!price.toString(3).equals("padded 3") || ("" + price).startsWith("padded")) {
            throw new AssertionError();
        }
    }
}
