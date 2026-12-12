public class Program {
    int base = 10;

    class Inner {
        int value() {
            return /*[*/Program.this.base + 1/*]*/;
        }
    }

    public static void main(String[] args) {
        int result = new Program().new Inner().value();
        if (result != 11) {
            throw new AssertionError(result);
        }
    }
}
