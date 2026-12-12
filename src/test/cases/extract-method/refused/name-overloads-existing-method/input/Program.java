public class Program {
    static String describe(Object value) {
        return "object " + value;
    }

    public static void main(String[] args) {
        int value = 2;
        int doubled = /*[*/value * 2/*]*/;
        Object description = describe(doubled);
        if (!description.equals("object 4")) {
            throw new AssertionError(description);
        }
    }
}
