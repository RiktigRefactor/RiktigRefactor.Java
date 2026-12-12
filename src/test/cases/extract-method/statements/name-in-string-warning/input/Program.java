public class Program {
    public static void main(String[] args) {
        int value = 2;
        int result = 0;
        /*[*/result = value * 2;/*]*/
        String label = "twice";
        if (result != 4 || label.length() != 5) {
            throw new AssertionError(result);
        }
    }
}
