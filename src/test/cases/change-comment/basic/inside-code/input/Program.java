public class Program {
    static int add(int a, int b) {
        return a + b;
    }

    static int total(int count) {
        return add(/*[*//* old *//*]*/ count, 1);
    }

    public static void main(String[] args) {
        int total = total(3);
        if (total != 4) {
            throw new AssertionError(total);
        }
    }
}
