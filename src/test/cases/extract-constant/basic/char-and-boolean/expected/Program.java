public class Program {
    static final boolean ENABLED = true;

    public static void main(String[] args) {
        char letter = 'x';
        boolean on = ENABLED;
        if (!on || letter != 'x') {
            throw new AssertionError(letter);
        }
    }
}
