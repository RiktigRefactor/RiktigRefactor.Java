package first;

public class Base {
    String title() {
        return "Base";
    }

    public static String nameOf(Base base) {
        return base.title();
    }
}
