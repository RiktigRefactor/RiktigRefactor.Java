public class Program {
    public static void main(String[] args) {
        double amount = 200;
        double tax = amount * /*[*/0.25/*]*/;
        if (tax != 50.0) {
            throw new AssertionError(tax);
        }
    }
}
