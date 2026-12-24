import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<Runnable> created = new ArrayList<>();
        /*|*/for (int i = 0; i < 2; i++) {
            created.add(() -> {});
        }
        if (created.get(0) != created.get(1)) {
            throw new AssertionError();
        }
    }
}
