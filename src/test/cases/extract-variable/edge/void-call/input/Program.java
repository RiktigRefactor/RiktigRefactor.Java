public class Program {
    static int calls = 0;
    static void touch() { calls++; }

    public static void main(String[] args) {
        /*[*/touch()/*]*/;
        if (calls != 1) {
            throw new AssertionError(calls);
        }
    }
}
