public class Program {
    static int calls;

    class Inner {
        Inner(int value) {}
    }

    static int next() {
        return ++calls;
    }

    static void create(Program outer) {
        outer.new Inner(/*[*/next()/*]*/);
    }

    public static void main(String[] args) {
        try {
            create(null);
        } catch (NullPointerException expected) {
            if (calls == 0) {
                return;
            }
        }
        throw new AssertionError(calls);
    }
}
