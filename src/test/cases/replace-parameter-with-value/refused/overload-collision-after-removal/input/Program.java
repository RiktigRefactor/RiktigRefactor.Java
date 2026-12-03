public class Program {
    static String show(String text) {
        return "one:" + text;
    }

    static String show(String text, int /*|*/times) {
        return "two:" + text + times;
    }

    public static void main(String[] args) {
        if (!show("a").equals("one:a") || !show("a", 2).equals("two:a2")) {
            throw new AssertionError();
        }
    }
}
