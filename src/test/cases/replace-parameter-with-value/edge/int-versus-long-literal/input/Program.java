public class Program {
    static String kind(Object /*|*/value) {
        return value.getClass().getSimpleName();
    }

    public static void main(String[] args) {
        if (!kind(1).equals("Integer") || !kind(1L).equals("Long")) {
            throw new AssertionError();
        }
    }
}
