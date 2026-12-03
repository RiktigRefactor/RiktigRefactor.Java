public class Program {
    public static void main(String[] args) {
        int x = 1;
        /*[*/x/*]*/ = 5;
        if (x != 5) {
            throw new AssertionError(x);
        }
    }
}
