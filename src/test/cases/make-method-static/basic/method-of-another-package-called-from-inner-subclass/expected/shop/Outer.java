package shop;

public class Outer {
    protected final String name;

    protected Outer(String name) {
        this.name = name;
    }

    static String who(Outer outer) {
        return outer.name;
    }

    class Inner extends other.Middle {
        String ask() {
            return Outer.who(Outer.this);
        }
    }

    public static String answer() {
        return new Outer("outer").new Inner().ask();
    }
}
