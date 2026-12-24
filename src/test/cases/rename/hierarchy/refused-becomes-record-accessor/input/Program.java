public class Program {
    record Point(int x) {
        public int /*|*/doubled() {
            return x * 2;
        }
    }

    public static void main(String[] args) {
        Object point = new Point(7);
        if (!(point instanceof Point(int x)) || x != 7) {
            throw new AssertionError();
        }
    }
}
