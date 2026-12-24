public class Program {
    static class Base {
        String greet(int /*|*/times) {
            return "base " + times;
        }
    }

    static class Derived extends Base {
        String greet() {
            return "derived";
        }
    }

    public static void main(String[] args) {
        Base base = new Derived();
        if (!base.greet(1).equals("base 1")) {
            throw new AssertionError();
        }
    }
}
