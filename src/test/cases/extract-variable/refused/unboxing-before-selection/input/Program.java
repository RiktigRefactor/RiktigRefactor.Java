public class Program {
    static int calls;

    static int next() {
        return ++calls;
    }

    static int add(int a, int b) {
        return a + b;
    }

    public static void main(String[] args) {
        Integer missing = null;
        try {
            add(missing, /*[*/next()/*]*/);
        } catch (NullPointerException e) {
            if (calls != 0) {
                throw new AssertionError(calls);
            }
        }
    }
}
