public class Program {
    public static void main(String[] args) {
        int width = 4;
        boolean /*|*/wide = width > 3 && !(width == 10);
        if (!wide) {
            throw new AssertionError(width);
        }
    }
}
