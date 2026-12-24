public class Program {
    static int iterations() {
        int count = 0;
        /*|*/for (int i = 2147483646; i <= 2147483647; i++) {
            count++;
            if (count == 5) {
                return count;
            }
        }
        return count;
    }

    public static void main(String[] args) {
        if (iterations() != 5) {
            throw new AssertionError();
        }
    }
}
