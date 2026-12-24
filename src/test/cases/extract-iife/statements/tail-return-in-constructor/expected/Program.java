public class Program {
    int v;

    Program() {}

    Program(int x) {
        ((java.util.function.ObjIntConsumer<Program>) (self, xArg) -> { if (xArg > 0) {
            return;
        }
        self.v = 2; }).accept(this, x);
    }

    public static void main(String[] args) throws Exception {
        if (new Program(1).v != 0 || new Program(-1).v != 2) {
            throw new AssertionError();
        }
    }
}
