public class Program {
    static String kind(Object value) {
        return switch (value) {
            case Integer number when /*[*/number > 5/*]*/ -> "big";
            case Integer number -> "small";
            default -> "other";
        };
    }

    public static void main(String[] args) {
        String kinds = kind(7) + " " + kind(1) + " " + kind("x");
        if (!kinds.equals("big small other")) {
            throw new AssertionError(kinds);
        }
    }
}
