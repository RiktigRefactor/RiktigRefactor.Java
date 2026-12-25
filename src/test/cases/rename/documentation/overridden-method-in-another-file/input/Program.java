public class Program {
    /** {@link shapes.Square#size()} */
    int any() {
        return new shapes.Square().size();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
