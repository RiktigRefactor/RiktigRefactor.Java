public class Program {
    static class /*|*/Plugin {}

    public static void main(String[] args) {
        if (Program.class.getResource("Program$Plugin.class") == null) {
            throw new AssertionError();
        }
    }
}
