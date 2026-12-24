public class Program {
    record Rect(int side) {
        Rect grown() {
            return new Rect(side + 1);
        }
    }

    public static void main(String[] args) {
        if (square().grown().side() != 4) {
            throw new AssertionError();
        }
    }

    private static Program.Rect square() {
        return new Rect(3);
    }
}
