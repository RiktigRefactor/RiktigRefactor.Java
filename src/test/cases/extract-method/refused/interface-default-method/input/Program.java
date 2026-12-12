public class Program {
    interface Shape {
        default int area(int side) {
            return /*[*/side * side/*]*/;
        }
    }

    public static void main(String[] args) {
        int area = new Shape() {}.area(2);
        if (area != 4) {
            throw new AssertionError(area);
        }
    }
}
