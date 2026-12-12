public class Base {
    String label(Object value) {
        return "base " + value;
    }

    static String describe(Base base) {
        return base.label(4);
    }
}
