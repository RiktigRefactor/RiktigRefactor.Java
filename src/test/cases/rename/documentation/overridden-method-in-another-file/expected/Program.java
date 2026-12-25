public class Program {
    /** {@link shapes.Square#width()} */
    int any() {
        return new shapes.Square().width();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
