public class Program {
    public static void main(String[] args) {
        int /*|*/count = 1;
        count = 2;
        if (count != 2) {
            throw new AssertionError(count);
        }
    }
}
