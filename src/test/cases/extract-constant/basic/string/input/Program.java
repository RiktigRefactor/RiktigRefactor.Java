public class Program {
    public static void main(String[] args) {
        String text = /*[*/"hello"/*]*/;
        if (!text.equals("hello")) {
            throw new AssertionError(text);
        }
    }
}
