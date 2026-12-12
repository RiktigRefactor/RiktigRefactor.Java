public class Program {
    public static void main(String[] args) {
        int found = -1;
        found = search(found);
        if (found != 1) {
            throw new AssertionError(found);
        }
    }

    private static int search(int found) {
        outer:
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (i * j == 2) {
                    found = i;
                    break outer;
                }
            }
        }
        return found;
    }
}
