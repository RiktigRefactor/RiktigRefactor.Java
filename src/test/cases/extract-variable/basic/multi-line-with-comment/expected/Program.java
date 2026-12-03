public class Program {
    public static void main(String[] args) {
        String first = "a";
        String second = "b";
        java.lang.String joined = first // the first part
                + second;
        String line = joined;
        if (!line.equals("ab")) {
            throw new AssertionError(line);
        }
    }
}
