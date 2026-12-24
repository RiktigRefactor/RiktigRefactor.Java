public class Program {
    static StringBuilder text = new StringBuilder("a");

    static String add() {
        text.append("z");
        return "|";
    }

    static Object all(Object local) {
        local += /*[*/add()/*]*/;
        return local;
    }

    public static void main(String[] args) {
        if (!all(text).equals("a|")) {
            throw new AssertionError();
        }
    }
}
