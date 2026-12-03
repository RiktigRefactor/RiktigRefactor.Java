public class Program {
    public static void main(String[] args) {
        int step = 3;
        int first = step * 2;
        int second = /*|*/step + 10;
        if (first != 6 || second != 13) {
            throw new AssertionError(second);
        }
    }
}
