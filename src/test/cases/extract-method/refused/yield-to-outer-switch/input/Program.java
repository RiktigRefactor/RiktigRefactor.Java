public class Program {
    public static void main(String[] args) {
        int value = 2;
        int result = switch (value) {
            case 2 -> {
                /*[*/int tripled = value * 3;
                yield tripled;/*]*/
            }
            default -> 0;
        };
        if (result != 6) {
            throw new AssertionError(result);
        }
    }
}
