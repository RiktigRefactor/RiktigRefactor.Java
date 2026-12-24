public class Program {
    static String check(Integer boxed) {
        try {
            /*|*/Integer unused = -boxed;
            return "reached";
        } catch (NullPointerException e) {
            return "thrown";
        }
    }

    public static void main(String[] args) {
        if (!check(null).equals("thrown")) {
            throw new AssertionError();
        }
    }
}
