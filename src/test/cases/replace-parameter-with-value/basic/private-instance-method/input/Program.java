public class Program {
    private final int base = 10;

    private int add(int amount, boolean /*|*/doubled) {
        return doubled ? (base + amount) * 2 : base + amount;
    }

    int total() {
        return add(1, true) + add(2, true);
    }

    public static void main(String[] args) {
        if (new Program().total() != 46) {
            throw new AssertionError();
        }
    }
}
