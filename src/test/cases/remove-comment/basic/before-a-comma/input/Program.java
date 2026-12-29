public class Program {
    static int add(int a, int b) {
        return a + b;
    }

    static int total(int count) {
        return add(count /*[*//* a *//*]*/, 1);
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
