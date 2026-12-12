public class Program {
    int base = 10;

    int run() {
        ((java.util.function.Consumer<Program>) (self) -> { class Doubler {
            int twice(int value) {
                return value * 2;
            }
        }
        self.base = new Doubler().twice(self.base); }).accept(this);
        return base;
    }

    public static void main(String[] args) {
        int result = new Program().run();
        if (result != 20) {
            throw new AssertionError(result);
        }
    }
}
