public class Program {
    static String greet(String /*|*/greeting, String name) {
        return greeting + ", " + name;
    }

    public static void main(String[] args) {
        if (!greet("Hello", "Ann").equals("Hello, Ann") || !greet("Hello", "Bo").equals("Hello, Bo")) {
            throw new AssertionError();
        }
    }
}
