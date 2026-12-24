import java.util.ArrayList;
import java.util.List;

public class Program {
    static void visit() {}

    public static void main(String[] args) {
        List<Runnable> created = new ArrayList<>();
        /*|*/for (int i = 0; i < 2; i++) {
            created.add(Program::visit);
        }
        if (created.get(0) != created.get(1)) {
            throw new AssertionError();
        }
    }
}
