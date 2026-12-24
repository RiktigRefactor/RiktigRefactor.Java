public class Program {
    static class Source {
        static int /*|*/twice(int value) {
            return value * 2;
        }
    }

    static class Target {}

    public static void main(String[] args) throws Exception {
        Object result = Source.class.getDeclaredMethod("twice", int.class).invoke(null, 21);
        if (!result.equals(42)) {
            throw new AssertionError(result);
        }
    }
}
