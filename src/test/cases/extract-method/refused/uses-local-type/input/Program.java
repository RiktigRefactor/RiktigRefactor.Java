public class Program {
    public static void main(String[] args) {
        record Pair(int first, int second) {}
        int result = /*[*/new Pair(3, 4).first()/*]*/;
        if (result != 3) {
            throw new AssertionError(result);
        }
    }
}
