public class Program {
    public static void main(String[] args) {
        int /*|*/one = 1;
        String text = "a" + one;
        if (text == "a1") {
            throw new AssertionError();
        }
    }
}
