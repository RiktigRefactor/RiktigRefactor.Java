public class Program {
    private final String name;

    Program(String name) {
        this.name = name;
    }

    private String /*|*/who() {
        return name;
    }

    class Inner extends Program {
        Inner() {
            super("inner");
        }

        String ask() {
            return who();
        }
    }

    public static void main(String[] args) {
        Program outer = new Program("outer");
        if (!outer.new Inner().ask().equals("outer")) {
            throw new AssertionError();
        }
    }
}
