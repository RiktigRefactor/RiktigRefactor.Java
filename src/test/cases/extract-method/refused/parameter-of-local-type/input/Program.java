public class Program {
    public static void main(String[] args) {
        record Pair(int first, int second) {}
        Pair pair = new Pair(1, 2);
        int result = /*[*/pair.first() + pair.second()/*]*/;
        if (result != 3) {
            throw new AssertionError(result);
        }
    }
}
