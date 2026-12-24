package first;

public class Base {
    String /*|*/name() {
        return "Base";
    }

    public static String nameOf(Base base) {
        return base.name();
    }
}
