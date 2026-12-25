public class Program {
    /** See {@link #twice(int)} and {@link Target}. */
    int any() {
        return Program.Target.twice(1) - 1;
    }

    static class Target {
        static int twice(int value) {
            return value * 2;
        }
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
