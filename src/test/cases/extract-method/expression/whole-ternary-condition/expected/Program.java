public class Program {


    static void check(boolean holds) {
        if (!holds) {
            throw new AssertionError();
        }
    }

    public static void main(String[] args) {
        String text = args.length == 0 ? "ab" : "a";
        String kind = (holdsHere(text)) ? "one" : "many";
        check(kind.equals("many"));
    }

    private static boolean holdsHere(String text) {
        return text.length() == 1;
    }
}
