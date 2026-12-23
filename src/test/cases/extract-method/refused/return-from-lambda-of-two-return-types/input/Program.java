public class Program {
    interface Loose {
        Object get();
    }

    interface Exact {
        String get();
    }

    interface Both extends Loose, Exact {}

    static String f() {
        Both both = () -> {
            /*[*/return "a";/*]*/
        };
        return both.get();
    }

    public static void main(String[] args) throws Exception {
        if (!f().equals("a")) {
            throw new AssertionError();
        }
    }
}
