public class Program {
    static <T extends Number & Comparable<T>> T larger(T first, T second) {
        return Program.<T>pick(first, second);
    }

    private static <T extends Number & Comparable<T>> T pick(T first, T second) {
        return first.compareTo(second) >= 0 ? first : second;
    }

    public static void main(String[] args) {
        int result = larger(1, 2);
        if (result != 2) {
            throw new AssertionError(result);
        }
    }
}
