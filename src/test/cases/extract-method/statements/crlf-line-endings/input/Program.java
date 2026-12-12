public class Program {
    public static void main(String[] args) {
        int count = 1;
        /*[*/if (count > 0) {
            count = count + 1;
        }/*]*/
        if (count != 2) {
            throw new AssertionError(count);
        }
    }
}
