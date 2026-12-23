public class Program {
    int v;

    Program() {}

    Program(int x) {
        extracted(x);
    }

    private void extracted(int x) {
        if (x > 0) {
            return;
        }
        this.v = 2;
    }

    public static void main(String[] args) throws Exception {
        if (new Program(1).v != 0 || new Program(-1).v != 2) {
            throw new AssertionError();
        }
    }
}
