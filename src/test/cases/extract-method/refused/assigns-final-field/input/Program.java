public class Program {
    final int value;

    Program(int start) {
        /*[*/this.value = start * 2;/*]*/
    }

    public static void main(String[] args) {
        int value = new Program(2).value;
        if (value != 4) {
            throw new AssertionError(value);
        }
    }
}
