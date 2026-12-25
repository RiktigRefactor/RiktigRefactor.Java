public class Program {


    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        int sum = 0;
        for (int i = 0; holdsHere(i); i++) {
            sum += i;
        }
        check(sum == 10);
    }

    private static boolean holdsHere(int i) {
        return i * i < 20;
    }
}
