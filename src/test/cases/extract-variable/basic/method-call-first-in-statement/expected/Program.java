public class Program {
    public static void main(String[] args) {
        String text = "  riktig ";
        int trimmedLength = text.trim().length();
        int doubled = trimmedLength * 2;
        if (doubled != 12) {
            throw new AssertionError(doubled);
        }
    }
}
