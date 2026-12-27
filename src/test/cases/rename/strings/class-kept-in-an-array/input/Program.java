public class Program {
    private static final String[] NAMES = {"Program$Factory"};

    public static class /*|*/Factory {}

    public static void main(String[] args) throws ReflectiveOperationException {
        for (String name : NAMES) {
            Class.forName(name).getDeclaredConstructor().newInstance();
        }
    }
}
