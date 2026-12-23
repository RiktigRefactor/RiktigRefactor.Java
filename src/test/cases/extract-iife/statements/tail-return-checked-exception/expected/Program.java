import java.io.IOException;

public class Program {
    static int f(int x) throws IOException {
        interface Extracted { int apply(int xArg) throws java.io.IOException; }
        return ((Extracted) (xArg) -> { if (xArg > 0) {
            return 1;
        }
        throw new IOException("negative"); }).apply(x);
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
