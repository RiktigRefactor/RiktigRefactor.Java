public class Program {
    public static void main(String[] args) {
        String first = "a";
        String second = "b";
        String line = /*[*/first // the first part
                + second/*]*/;
        if (!line.equals("ab")) {
            throw new AssertionError(line);
        }
    }
}
