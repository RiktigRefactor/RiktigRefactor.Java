public class Program {
    public static void main(String[] args) {
        if (Helper.label("x", 2).length() != 4 || Helper.twice() != 9) {
            throw new AssertionError();
        }
    }
}
