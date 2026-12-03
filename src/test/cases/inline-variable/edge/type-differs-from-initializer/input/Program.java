public class Program {
    public static void main(String[] args) {
        byte /*|*/small = 1;
        Object boxed = small;
        if (!(boxed instanceof Byte)) {
            throw new AssertionError(boxed);
        }
    }
}
