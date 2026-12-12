public class Program {
    static int doubled(int value) {
        int result = 0;
        /*[*/result = value * 2;/*]*/
        return result;
    } // end of doubled

    public static void main(String[] args) {
        int result = doubled(2);
        if (result != 4) {
            throw new AssertionError(result);
        }
    }
}
