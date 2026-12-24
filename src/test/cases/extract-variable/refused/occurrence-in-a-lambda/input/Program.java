public class Program {
    static int sum(int count) {
        int first = /*[*/count + 1/*]*/;
        java.util.function.IntSupplier later = () -> /*additionalOccurrences:[*/count + 1/*additionalOccurrences:]*/;
        return first + later.getAsInt();
    }

    public static void main(String[] args) {
        check(sum(1) == 4);
    }

    static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError();
        }
    }
}
