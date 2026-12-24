public class Program {
    static String log = "";

    static class Created {
        static {
            log += "init ";
        }

        Created(int value) {}
    }

    static int next(int by) {
        log += "argument ";
        return by;
    }

    public static void main(String[] args) {
        new Created(/*|*/next(1));
        if (!log.equals("init argument ")) {
            throw new AssertionError(log);
        }
    }
}
