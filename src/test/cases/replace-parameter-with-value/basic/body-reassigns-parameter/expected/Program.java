public class Program {
    static int countdown() {
        int start = 3;
        int steps = 0;
        while (start > 0) {
            start--;
            steps++;
        }
        return steps;
    }

    public static void main(String[] args) {
        if (countdown() != 3 || countdown() != 3) {
            throw new AssertionError();
        }
    }
}
