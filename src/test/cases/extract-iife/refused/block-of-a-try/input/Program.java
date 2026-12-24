public class Program {
    public static void main(String[] args) {
        try /*[*/{
            Integer.parseInt("x");
        }/*]*/ catch (NumberFormatException expected) {
            return;
        }
        throw new AssertionError();
    }
}
