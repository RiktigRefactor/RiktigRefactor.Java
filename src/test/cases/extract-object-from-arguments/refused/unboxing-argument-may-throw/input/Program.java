public class Program {
    static int calls;

    static int next() {
        return ++calls;
    }

    static int sum(int /*|*/a, int b, int c) {
        return a + b + c;
    }

    public static void main(String[] args) {
        Integer missing = null;
        try {
            sum(1, next(), missing);
        } catch (NullPointerException e) {
            if (calls != 1) {
                throw new AssertionError(calls);
            }
        }
    }
}
