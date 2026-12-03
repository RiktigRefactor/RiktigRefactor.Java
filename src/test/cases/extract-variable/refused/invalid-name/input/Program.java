public class Program {
    static int one() { return 1; }

    public static void main(String[] args) {
        int v = /*[*/one()/*]*/ + 1;
        if (v != 2) {
            throw new AssertionError(v);
        }
    }
}
