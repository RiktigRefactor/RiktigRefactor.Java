public class Program {
    static class Helper {
        static String name() {
            return "member";
        }
    }

    static String seen = "";

    static void show() {
        seen += Helper.name();
    }

    public static void main(String[] args) {
        class Helper {
            static String name() {
                return "local";
            }
        }
        /*|*/show();
        if (!seen.equals("member") || !Helper.name().equals("local")) {
            throw new AssertionError(seen);
        }
    }
}
