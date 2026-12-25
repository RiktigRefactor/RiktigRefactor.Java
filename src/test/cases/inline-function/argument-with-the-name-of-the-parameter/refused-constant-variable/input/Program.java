public class Program {
    static String text(int c) {
        String result = "a" + c;
        return result;
    }

    public static void main(String[] args) {
        final int c = 3;
        String made = /*|*/text(c);
        if (made == "a3") {
            throw new AssertionError();
        }
    }
}
