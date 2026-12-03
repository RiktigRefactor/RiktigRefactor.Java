public class Program {
    public static void main(String[] args) {
        int v = 1 + /*[*/4/*]*/ * args.length + 1;
        if (v != 2) {
            throw new AssertionError(v);
        }
    }
}
