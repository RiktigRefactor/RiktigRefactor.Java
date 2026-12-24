public class Program {
    static int twice(int value) {
        return value * 2;
    }


    public static void main(String[] args) {
        if (twice(1) != 2 || twice(1) != 2) {
            throw new AssertionError();
        }
    }
}
