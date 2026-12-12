public class Program {
    final String text;

    <T> Program(T value) {
        T copy = value;
        this.text = Program.<T>show(copy);
    }

    private static <T> String show(T copy) {
        return String.valueOf(copy);
    }

    public static void main(String[] args) {
        String text = new Program(5).text;
        if (!text.equals("5")) {
            throw new AssertionError(text);
        }
    }
}
