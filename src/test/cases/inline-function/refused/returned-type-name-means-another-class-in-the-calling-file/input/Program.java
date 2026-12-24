package app;

public class Program {
    public static void main(String[] args) {
        int larger = shop.Sizes./*|*/larger(1, 2);
        if (larger != 2) {
            throw new AssertionError(larger);
        }
    }
}

class Math {
    static int max(int a, int b) {
        return -1;
    }
}
