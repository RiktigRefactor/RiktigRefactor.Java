public class Program {
    static final double RATE = 0.25;

    public static void main(String[] args) {
        double amount = 200;
        double tax = amount * RATE;
        if (tax != 50.0) {
            throw new AssertionError(tax);
        }
    }
}
