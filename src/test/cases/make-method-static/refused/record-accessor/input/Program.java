public class Program {
    record Point(int x) {
        public int /*|*/x() {
            return x * 10;
        }
    }

    public static void main(String[] args) {
        Point point = new Point(7);
        if (point.x() != 70 || !((Object) point instanceof Point(int x)) || x != 70) {
            throw new AssertionError();
        }
    }
}
