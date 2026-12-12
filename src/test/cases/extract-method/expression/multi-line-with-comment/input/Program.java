public class Program {
    public static void main(String[] args) {
        int first = 1;
        int second = 2;
        int result = /*[*/first // the base
                + second * 2/*]*/;
        if (result != 5) {
            throw new AssertionError(result);
        }
    }
}
