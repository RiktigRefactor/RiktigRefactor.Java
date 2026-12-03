public class Program {
    static int total = 0;

    static void add(Object value) {
        if (!(value instanceof Integer number)) {
            return;
        }
        total += number;
    }

    public static void main(String[] args) {
        add(5);
        add("text");
        add(7);
        if (total != 12) {
            throw new AssertionError(total);
        }
    }
}
