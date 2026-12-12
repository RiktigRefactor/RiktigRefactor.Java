public class Program extends Base {
    public static void main(String[] args) {
        int value = 2;
        int result = /*[*/value * 2/*]*/;
        if (result != 4 || !Base.describe(new Program()).equals("base 4")) {
            throw new AssertionError(result);
        }
    }
}
