public class Program {
    public static void main(String[] args) throws Exception {
        int count = 1;
        /*[*/(count) += 1;/*]*/
        if (count != 2) {
            throw new AssertionError(count);
        }
    }
}
