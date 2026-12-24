public class Program {
    static StringBuilder text = new StringBuilder("a");

    static String add() {
        text.append("z");
        return "|";
    }

    static String all(StringBuilder local) {
        return local + /*[*/add()/*]*/;
    }

    public static void main(String[] args) {
        if (!all(text).equals("a|")) {
            throw new AssertionError();
        }
    }
}
