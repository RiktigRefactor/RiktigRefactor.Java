public class Program {
    /**
     * A sum.
     *
     * @param amount how many; amount is not negative
     * @param other what to add
     * @param <T> amount
     */
    static <T> int sum(int /*|*/amount, int other) {
        return amount + other;
    }

    int any() {
        return sum(1, 0);
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
