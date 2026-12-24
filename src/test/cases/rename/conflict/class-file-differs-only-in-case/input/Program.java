public class Program {
    static class Alpha {
        int value = 1;
    }

    static class /*|*/Beta {
        int value = 2;
    }

    public static void main(String[] args) {
        if (new Alpha().value + new Beta().value != 3) {
            throw new AssertionError();
        }
    }
}
