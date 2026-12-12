public class Program {
    static String kind(Object value) {
        return switch (value) {
            case Integer number when isBig(number) -> "big";
            case Integer number -> "small";
            default -> "other";
        };
    }

    private static boolean isBig(Integer number) {
        return number > 5;
    }

    public static void main(String[] args) {
        String kinds = kind(7) + " " + kind(1) + " " + kind("x");
        if (!kinds.equals("big small other")) {
            throw new AssertionError(kinds);
        }
    }
}
