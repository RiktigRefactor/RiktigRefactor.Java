import java.util.ArrayList;
import java.util.List;

public class Program {
    public static void main(String[] args) {
        List<Object> created = new ArrayList<>();
        /*|*/for (int i = 0; i < 2; i++) {
            created.add(new Object() {});
        }
        if (created.get(0).getClass() != created.get(1).getClass()) {
            throw new AssertionError();
        }
    }
}
