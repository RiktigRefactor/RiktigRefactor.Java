import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<String> trace = new ArrayList<>();

    static class Util {
    }

    interface Quiet {
        int LEVEL = loud();

        void speak();
    }

    static int loud() {
        trace.add("Quiet initialized");
        return 1;
    }

    abstract static class Target implements Quiet {
        static final String NAME = "target";
        static int[] table = new int[3];
        static List<String> names = new ArrayList<>();

        static int twice(int n) {
            return n * 2;
        }
    }

    public static void main(String[] args) {
        int result = Program.Target.twice(3);
        if (result != 6 || !trace.isEmpty()) {
            throw new AssertionError(trace);
        }
    }
}
