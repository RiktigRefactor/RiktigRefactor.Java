import java.util.ArrayList;
import java.util.List;

public class Program {
    static final List<Runnable> created = new ArrayList<>();

    static void visit() {}

    static void register() {
        created.add(Program::visit);
    }

    public static void main(String[] args) {
        /*|*/register();
        register();
        // One place creates one object.
        for (int i = 0; i < 2; i++) {
            register();
        }
        checkThatTheyAreTheSame();
    }

    static void checkThatTheyAreTheSame() {
        if (created.stream().distinct().count() != 1) {
            throw new AssertionError();
        }
    }
}
