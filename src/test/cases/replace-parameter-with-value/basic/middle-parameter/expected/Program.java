public class Program {
    static int combine(int a, int b) {
        int scale = 3;
        return (a + b) * scale;
    }

    public static void main(String[] args) {
        if (combine(1, 2) != 9 || combine(4, 5) != 27) {
            throw new AssertionError();
        }
    }
}
