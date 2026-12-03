public class Program {
    static String greet(String name) {
        String greeting = "Hello";
        return greeting + ", " + name;
    }

    public static void main(String[] args) {
        if (!greet("Ann").equals("Hello, Ann") || !greet("Bo").equals("Hello, Bo")) {
            throw new AssertionError();
        }
    }
}
