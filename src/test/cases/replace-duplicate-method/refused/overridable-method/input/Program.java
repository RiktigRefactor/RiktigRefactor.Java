public class Program {
    int /*keep:|*/size() {
        return 1;
    }

    int /*|*/count() {
        return 1;
    }

    static class Sub extends Program {
        @Override
        int size() {
            return 2;
        }
    }

    public static void main(String[] args) {
        if (new Sub().size() != 2 || new Program().count() != 1) {
            throw new AssertionError();
        }
    }
}
