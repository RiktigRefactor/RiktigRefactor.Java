public class Program {
    public static void main(String[] args) {
        int /*|*/base = 2 + 3;
        int scaled = base * 4;
        if (scaled != 20) {
            throw new AssertionError(scaled);
        }
    }
}
