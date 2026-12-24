public class Program {
    public static void main(String[] args) {
        String seen = "";
        /*|*/for (final int x : new int[] {1}) {
            seen += ("v" + x == "v1") + " " + String.valueOf(args.length == 0 ? 'a' : x);
        }
        if (!seen.equals("false 97")) {
            throw new AssertionError(seen);
        }
    }
}
