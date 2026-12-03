public class Program {
    public static void main(String[] args) {
        String s = "hello";
        int r = 0;
        switch (s) {
            case /*[*/"hello"/*]*/:
                r = 1;
                break;
            default:
                r = 2;
        }
        if (r != 1) {
            throw new AssertionError(r);
        }
    }
}
