public class Program {
    static class /*|*/Launcher {
        static void main() {}
    }

    public static void main(String[] args) throws Exception {
        String givenToTheLauncher = String.join("$", "Program", "Launcher");
        Class.forName(givenToTheLauncher).getDeclaredMethod("main").invoke(null);
    }
}
