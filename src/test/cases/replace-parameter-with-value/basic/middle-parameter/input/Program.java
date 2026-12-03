public class Program {
    static int combine(int a, int /*|*/scale, int b) {
        return (a + b) * scale;
    }

    public static void main(String[] args) {
        if (combine(1, 3, 2) != 9 || combine(4, 3, 5) != 27) {
            throw new AssertionError();
        }
    }
}
