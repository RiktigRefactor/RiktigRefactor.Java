public class Program {
    private int /*keep:|*/doubled(int value) {
        return value * 2;
    }

    private int /*|*/twice(int value) {
        return value * 2;
    }

    public final int tripled(int value) {
        return value * 3;
    }

    int run() {
        return twice(4) + this.twice(1) + doubled(1) + tripled(1);
    }

    public static void main(String[] args) {
        if (new Program().run() != 15) {
            throw new AssertionError();
        }
    }
}
