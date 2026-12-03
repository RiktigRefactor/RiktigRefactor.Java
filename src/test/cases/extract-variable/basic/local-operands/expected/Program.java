public class Program {
    static int totalCost(int price, int qty, int shipping) {
        int subtotal = price * qty;
        return subtotal + shipping;
    }

    public static void main(String[] args) {
        if (totalCost(3, 4, 5) != 17) {
            throw new AssertionError(totalCost(3, 4, 5));
        }
    }
}
