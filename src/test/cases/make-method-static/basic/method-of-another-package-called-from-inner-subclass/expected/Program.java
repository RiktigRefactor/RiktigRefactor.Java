package app;

public class Program {
    public static void main(String[] args) {
        if (!shop.Outer.answer().equals("outer")) {
            throw new AssertionError();
        }
    }
}
