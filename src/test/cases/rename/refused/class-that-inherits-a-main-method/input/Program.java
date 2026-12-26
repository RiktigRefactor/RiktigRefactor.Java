public class Program {
    static class Base {
        static void main() {}
    }

    static class /*|*/Launcher extends Base {}

    public static void main(String[] args) throws Exception {
        String givenToTheLauncher = String.join("$", "Program", "Launcher");
        Class.forName(givenToTheLauncher).getMethod("toString");
    }
}
