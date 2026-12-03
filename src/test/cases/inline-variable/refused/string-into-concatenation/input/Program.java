public class Program {
    public static void main(String[] args) {
        String /*|*/greeting = "hello";
        String message = greeting + " world";
        if (!message.equals("hello world")) {
            throw new AssertionError(message);
        }
    }
}
