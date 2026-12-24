public class Program {
    private final String name;

    Program(String name) {
        this.name = name;
    }

    private static String who(Program program) {
        return program.name;
    }

    class Inner extends Program {
        Inner() {
            super("inner");
        }

        String ask() {
            return Program.who(Program.this);
        }
    }

    public static void main(String[] args) {
        Program outer = new Program("outer");
        if (!outer.new Inner().ask().equals("outer")) {
            throw new AssertionError();
        }
    }
}
