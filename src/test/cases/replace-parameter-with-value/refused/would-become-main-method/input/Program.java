public class Program {
    static class Tool {
        static String main(String[] args, int /*|*/level) {
            return "level " + level;
        }
    }

    public static void main(String[] args) {
        if (!Tool.main(args, 1).equals("level 1")) {
            throw new AssertionError();
        }
    }
}
