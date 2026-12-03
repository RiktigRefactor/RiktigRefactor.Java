public class Program {
    public static void main(String[] args) {
        int zero = 0;
        try {
            /*|*/int unused = 1 / zero;
        } catch (ArithmeticException expected) {
            return;
        }
        throw new IllegalStateException("exception lost");
    }
}
