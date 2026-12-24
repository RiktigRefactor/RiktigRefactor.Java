package base;

public class Base {
    String /*|*/label() {
        return "package";
    }

    public static String labelOf(Base base) {
        return base.label();
    }
}
