public class Program {
    static class Base {
        final int value;

        Base(int value) {
            this.value = value;
        }
    }

    static class Derived extends Base {
        Derived(int start) {
            int doubled = /*[*/start * 2/*]*/;
            super(doubled);
        }
    }

    public static void main(String[] args) {
        int value = new Derived(2).value;
        if (value != 4) {
            throw new AssertionError(value);
        }
    }
}
