package shop;

public class Outer {
    protected final String name;

    protected Outer(String name) {
        this.name = name;
    }

    String /*|*/who() {
        return name;
    }

    class Inner extends other.Middle {
        String ask() {
            return who();
        }
    }

    public static String answer() {
        return new Outer("outer").new Inner().ask();
    }
}
