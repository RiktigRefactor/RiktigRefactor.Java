public class Program {
    static String kind(int value) {
        return "int";
    }

    static String kind(long value) {
        return "long";
    }

    public static void main(String[] args) {
        String seen = "";
        /*|*/for (var x : new long[] {1}) {
            seen += kind(x);
        }
        if (!seen.equals("long")) {
            throw new AssertionError(seen);
        }
    }
}
