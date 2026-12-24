public class Program {
    static class Tool {}

    static class Launcher {
        static int /*|*/main(Tool tool, String[] args) {
            return args.length;
        }
    }

    public static void main(String[] args) {
        if (Launcher.main(new Tool(), args) != args.length) {
            throw new AssertionError();
        }
    }
}
