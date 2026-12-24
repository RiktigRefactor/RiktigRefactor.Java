public class Program {
    public static void main(String[] args) {
        if (new Helper().value != 1) {
            throw new AssertionError();
        }
    }
}
