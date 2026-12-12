public class Program {
    public static void main(String[] args) {
        int count = 4;
        int result = /*[*/Math.max(count, 2)/*]*/;
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
