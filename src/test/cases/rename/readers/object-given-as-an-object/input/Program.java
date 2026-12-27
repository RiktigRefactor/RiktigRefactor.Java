public class Program {
    static class Order {
        int /*|*/total = 3;
    }

    /** Finds the names of the fields, as a library for JSON does. */
    static String describe(Object object) {
        StringBuilder text = new StringBuilder();
        for (var field : object.getClass().getDeclaredFields()) {
            text.append(field.getName().length()).append(' ');
        }
        return text.toString();
    }

    public static void main(String[] args) {
        String described = describe(new Order());
        if (!described.equals("5 ")) {
            throw new AssertionError(described);
        }
    }
}
