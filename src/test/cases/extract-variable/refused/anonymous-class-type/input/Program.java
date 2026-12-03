public class Program {
    public static void main(String[] args) {
        String s = /*[*/new Object() { public String toString() { return "a"; } }/*]*/.toString();
        if (!s.equals("a")) {
            throw new AssertionError(s);
        }
    }
}
