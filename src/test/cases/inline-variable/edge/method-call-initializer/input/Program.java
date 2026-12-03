public class Program {
    static int calls = 0;

    static int next() {
        calls++;
        return calls;
    }

    public static void main(String[] args) {
        int /*|*/first = next();
        int sum = first + first;
        if (sum != 2 || calls != 1) {
            throw new AssertionError(calls);
        }
    }
}
