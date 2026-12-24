public class Program {
    static String log = "";

    static class Created {
        static final int LIMIT = 3;
        final int value;

        Created(int value) {
            this.value = value;
        }
    }

    static int next() {
        log += "argument ";
        return 1;
    }

    public static void main(String[] args) {
        int argument = next();
        Created created = new Created(argument);
        if (!log.equals("argument ") || created.value != 1) {
            throw new AssertionError(log);
        }
    }
}
