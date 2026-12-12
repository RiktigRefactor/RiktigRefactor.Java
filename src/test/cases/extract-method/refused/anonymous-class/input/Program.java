import java.util.function.*;

public class Program {
    public static void main(String[] args) {
        IntUnaryOperator square = new IntUnaryOperator() {
            @Override
            public int applyAsInt(int side) {
                return /*[*/side * side/*]*/;
            }
        };
        int area = square.applyAsInt(2);
        if (area != 4) {
            throw new AssertionError(area);
        }
    }
}
