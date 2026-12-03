public class Program {
    static int compute() { return 4; }
    static int field = 2 * /*[*/compute()/*]*/;

    public static void main(String[] args) {
        if (field != 8) {
            throw new AssertionError(field);
        }
    }
}
