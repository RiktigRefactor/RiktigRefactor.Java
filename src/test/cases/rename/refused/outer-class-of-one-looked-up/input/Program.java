public class Program {
    static class /*|*/Forms {
        static class Circle {}
    }

    public static void main(String[] args) throws Exception {
        if (!Class.forName("Program$Forms$Circle").getSimpleName().equals("Circle")) {
            throw new AssertionError();
        }
    }
}
