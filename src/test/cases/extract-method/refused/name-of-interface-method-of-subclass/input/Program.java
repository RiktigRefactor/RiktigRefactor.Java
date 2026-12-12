public class Program {
    public static void main(String[] args) {
        String joined = /*[*/String.join("", "hel", "lo")/*]*/;
        if (!joined.equals("hello")) {
            throw new AssertionError(joined);
        }
        String fromSubclass = new Subclass().greet();
        if (!fromSubclass.equals("hello")) {
            throw new AssertionError(fromSubclass);
        }
    }
}
