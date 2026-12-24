public class Program {
    enum Color {
        /*|*/RED
    }

    public static void main(String[] args) {
        if (Color.valueOf("RED").ordinal() != 0) {
            throw new AssertionError();
        }
    }
}
