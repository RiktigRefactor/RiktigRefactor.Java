/// See [#tiny()], [the small one][Program#tiny()] and {@link #tiny()}.
public class Program {
    int tiny() {
        return 1;
    }

    int any() {
        return tiny();
    }

    public static void main(String[] args) {
        if (new Program().any() != 1) {
            throw new AssertionError();
        }
    }
}
