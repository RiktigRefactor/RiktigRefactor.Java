public class Program {
    record Rect(int side) {
        Rect grown() {
            return new Rect(side + 1);
        }
    }

    public static void main(String[] args) {
        if (/*[*/new Rect(3)/*]*/.grown().side() != 4) {
            throw new AssertionError();
        }
    }
}
