public class Program {
    static int sum(int /*|*/count) {
        class Counter {
            int val$total = 2;

            int sum() {
                return count + val$total;
            }
        }
        return new Counter().sum();
    }

    public static void main(String[] args) {
        if (sum(1) != 3) {
            throw new AssertionError();
        }
    }
}
