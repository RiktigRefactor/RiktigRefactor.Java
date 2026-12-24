public class Program {
    static String /*keep:|*/describe(Object value) {
        return "object";
    }

    static String describe(String value) {
        return "string";
    }

    static String /*|*/other(Object value) {
        return "object";
    }

    public static void main(String[] args) {
        if (!other("text").equals("object") || !describe("text").equals("string")) {
            throw new AssertionError();
        }
    }
}
