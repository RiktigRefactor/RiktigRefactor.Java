public class Program {
    static class Nested {
        int scale(int value) {
            return value * 3;
        }

        int tripled() {
            return scale(1);
        }
    }

    public static void main(String[] args) {
        int value = 2;
        int result = /*[*/value * 2/*]*/;
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
