public class Program {
    /** Triples a value. */
    static int thrice(int value) {
        return value * 3;
    }

    public static void main(String[] args) {
        if (Target.twice(2) != 4) {
            throw new AssertionError();
        }
    }
}
