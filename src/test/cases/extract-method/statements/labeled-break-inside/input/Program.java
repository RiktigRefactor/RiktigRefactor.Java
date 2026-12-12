public class Program {
    public static void main(String[] args) {
        int found = -1;
        /*[*/outer:
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (i * j == 2) {
                    found = i;
                    break outer;
                }
            }
        }/*]*/
        if (found != 1) {
            throw new AssertionError(found);
        }
    }
}
