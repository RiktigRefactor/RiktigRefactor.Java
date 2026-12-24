public class Program {
    static String log = "";

    static class Created {
        static {
            log += "init ";
        }

        Created(int value) {}
    }

    static int next() {
        log += "argument ";
        return 1;
    }

    public static void main(String[] args) {
        new Created(/*[*/next()/*]*/);
        if (!log.equals("init argument ")) {
            throw new AssertionError(log);
        }
    }
}
