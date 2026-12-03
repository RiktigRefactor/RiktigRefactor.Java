public class Program {
    static class Base {
        int scale(int /*|*/factor) {
            return factor * 2;
        }
    }

    static class Derived extends Base {
        @Override
        int scale(int factor) {
            return factor * 3;
        }
    }

    public static void main(String[] args) {
        Base base = new Derived();
        if (base.scale(2) != 6 || new Base().scale(2) != 4) {
            throw new AssertionError();
        }
    }
}
