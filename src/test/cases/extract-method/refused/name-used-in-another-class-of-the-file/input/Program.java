public class Program {
    public static void main(String[] args) {
        int value = 2;
        int result = /*[*/value * 2/*]*/;
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}

class Other {
    static int helper() {
        return 1;
    }
}
