public class Program {
    private static final String METHOD = "twice";

    static int /*|*/twice(int value) {
        return value * 2;
    }

    public static void main(String[] args) throws Exception {
        Object result = Program.class.getDeclaredMethod(METHOD, int.class).invoke(null, 21);
        if (!result.equals(42)) {
            throw new AssertionError(result);
        }
    }
}
