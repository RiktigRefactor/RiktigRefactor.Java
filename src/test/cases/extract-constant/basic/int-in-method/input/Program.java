public class Program {
    public static void main(String[] args) {
        int qty = 4;
        int total = qty * /*[*/25/*]*/;
        if (total != 100) {
            throw new AssertionError(total);
        }
    }
}
