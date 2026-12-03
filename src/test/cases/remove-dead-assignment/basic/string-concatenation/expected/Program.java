public class Program {
    public static void main(String[] args) {
        String name = "a";
        if (!name.equals("a")) {
            throw new IllegalStateException();
        }
    }
}
