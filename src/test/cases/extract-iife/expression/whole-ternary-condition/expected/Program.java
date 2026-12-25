public class Program {


    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        String text = args.length == 0 ? "ab" : "a";
        String kind = (((java.util.function.Predicate<java.lang.String>) (textArg) -> textArg.length() == 1).test(text)) ? "one" : "many";
        check(kind.equals("many"));
    }
}
