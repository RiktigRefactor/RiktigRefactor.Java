public class Program {
    static class /*|*/Fast {
        static class Inner {
            static native int add(int a, int b);
        }
    }

    public static void main(String[] args) {
        try {
            Fast.Inner.add(1, 2);
            throw new AssertionError();
        } catch (UnsatisfiedLinkError expected) {
            // The program has no native code.
        }
    }
}
