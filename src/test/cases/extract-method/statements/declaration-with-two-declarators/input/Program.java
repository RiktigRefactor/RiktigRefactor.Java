public class Program {
    public static void main(String[] args) throws Exception {
        int count = 1;
        /*[*/int previous = count++, current = count;/*]*/
        if (count != 2) {
            throw new AssertionError(count);
        }
    }
}
