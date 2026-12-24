public class Program {
    public static void main(String[] args) {
        int /*|*/one = 1;
        final int count = one;
        String text = "a" + count;
        if (text == "a1") {
            throw new AssertionError();
        }
    }
}
