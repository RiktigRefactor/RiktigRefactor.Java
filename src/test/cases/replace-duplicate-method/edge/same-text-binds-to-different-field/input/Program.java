public class Program {
    static int offset = 100;

    static int /*keep:|*/shifted(int value, int offset) {
        return value + offset;
    }

    static int /*|*/shiftedByField(int value, int unused) {
        return value + offset;
    }

    public static void main(String[] args) {
        if (shifted(1, 2) != 3 || shiftedByField(1, 2) != 101) {
            throw new AssertionError();
        }
    }
}
