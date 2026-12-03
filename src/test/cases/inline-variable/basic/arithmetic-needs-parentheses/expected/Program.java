public class Program {
    public static void main(String[] args) {
        int scaled = (2 + 3) * 4;
        if (scaled != 20) {
            throw new AssertionError(scaled);
        }
    }
}
