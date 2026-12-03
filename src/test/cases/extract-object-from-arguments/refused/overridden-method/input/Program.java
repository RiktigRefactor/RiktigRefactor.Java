public class Program {
    static void check(boolean ok, Object detail) { if (!ok) throw new AssertionError(detail); }

    static class Base {
        int /*|*/size(int a, int b) {
            return a + b;
        }
    }

    static class Derived extends Base {
        @Override
        int size(int a, int b) { return a * b; }
    }

    public static void main(String[] args) {
        Base base = new Derived();
        check(base.size(2, 3) == 6, "dispatch");
    }
}
