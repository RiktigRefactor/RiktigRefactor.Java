package app;

public class Main {
    public static void main(String[] args) {
        if (Price.total(2) != 6) {
            throw new AssertionError();
        }
    }
}
