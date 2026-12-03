public class Program {
    public static void main(String[] args) {
        int width = 4;
        if (!(width > 3 && !(width == 10))) {
            throw new AssertionError(width);
        }
    }
}
