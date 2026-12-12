public class Program {
    public static void main(String[] args) {
        class Square {
            int area(int side) {
                return /*[*/side * side/*]*/;
            }
        }
        int area = new Square().area(2);
        if (area != 4) {
            throw new AssertionError(area);
        }
    }
}
