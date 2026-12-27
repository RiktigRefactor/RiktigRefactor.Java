public class Program {
    enum Color {
        /*|*/RED,
        BLUE
    }

    public static void main(String[] args) {
        String name = new StringBuilder("DER").reverse().toString();
        if (Color.valueOf(name) != Color.RED) {
            throw new AssertionError();
        }
    }
}
