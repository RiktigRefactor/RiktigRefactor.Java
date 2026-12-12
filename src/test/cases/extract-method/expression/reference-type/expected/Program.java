import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        String name = "Ada";
        String greeting = extracted(name);
        if (!greeting.equals("Hello, ADA")) {
            throw new AssertionError(greeting);
        }
    }

    private static String extracted(String name) {
        return "Hello, " + name.toUpperCase();
    }
}
