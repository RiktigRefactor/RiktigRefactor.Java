enum Color {
    RED;

    int code() {
        return /*[*/3/*]*/;
    }
}

public class Program {
    public static void main(String[] args) {
        if (Color.RED.code() != 3) {
            throw new AssertionError(1);
        }
    }
}
