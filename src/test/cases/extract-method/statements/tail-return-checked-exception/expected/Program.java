import java.io.IOException;

public class Program {
    static int f(int x) throws IOException {
        return extracted(x);
    }

    private static int extracted(int x) throws IOException {
        if (x > 0) {
            return 1;
        }
        throw new IOException("negative");
    }

    public static void main(String[] args) throws Exception {
        if (f(1) != 1) {
            throw new AssertionError();
        }
        try {
            f(0);
            throw new AssertionError();
        } catch (IOException expected) {
        }
    }
}
