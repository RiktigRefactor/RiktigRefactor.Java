public class Program {
    public static void main(String[] args) {
        String name = "a";
        /*|*/String greeting = "hi " + name;
        if (!name.equals("a")) {
            throw new IllegalStateException();
        }
    }
}
