public class Program {
    public static void main(String[] args) {
        int base = 10;
        int v = base + /*[*/-5/*]*/;
        if (v != 5) {
            throw new AssertionError(v);
        }
    }
}
