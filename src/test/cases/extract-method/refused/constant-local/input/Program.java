public class Program {
    static boolean isTheInternedString(String text) {
        return text == "ab";
    }

    public static void main(String[] args) {
        final String suffix = "b";
        boolean interned = /*[*/isTheInternedString("a" + suffix)/*]*/;
        if (!interned) {
            throw new AssertionError("the concatenation is no longer a constant");
        }
    }
}
