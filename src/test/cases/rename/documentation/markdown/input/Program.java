/// See [#small()], [the small one][Program#small()] and {@link #small()}.
public class Program {
    int /*|*/small() {
        return 1;
    }

    int any() {
        return small();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
