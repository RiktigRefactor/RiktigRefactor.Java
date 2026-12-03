public class Program {
    static final int PRICE = 25;

    public static void main(String[] args) {
        int qty = 4;
        int total = qty * PRICE;
        if (total != 100) {
            throw new AssertionError(total);
        }
    }
}
