public class Program {
    record Point(int x) {
        public int x(int /*|*/factor) {
            return this.x * factor;
        }
    }

    public static void main(String[] args) {
        Point point = new Point(7);
        if (point.x(10) != 70 || !((Object) point instanceof Point(int x)) || x != 7) {
            throw new AssertionError();
        }
    }
}
