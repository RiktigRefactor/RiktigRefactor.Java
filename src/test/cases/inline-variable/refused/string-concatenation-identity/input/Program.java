public class Program {
    static boolean sameObject(String name) {
        String /*|*/greeting = "hello " + name;
        return greeting == greeting;
    }

    public static void main(String[] args) {
        if (!sameObject("x")) {
            throw new AssertionError();
        }
    }
}
