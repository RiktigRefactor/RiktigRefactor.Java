public class Program {
    static int one() {
        return 1;
    }

    public static void main(String[] args) {
        String text = "a" + /*|*/one();
        if (text == "a1") {
            throw new AssertionError();
        }
    }
}
