public class Program {
    public static void main(String[] args) {
        String seen = "";
        /*|*/for (Object x : new long[] {1}) {
            seen += x.getClass().getSimpleName();
        }
        if (!seen.equals("Long")) {
            throw new AssertionError(seen);
        }
    }
}
