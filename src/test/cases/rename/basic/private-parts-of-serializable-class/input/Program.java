import java.io.Serializable;

public class Program implements Serializable {
    private int /*|*/total(int count) {
        Runnable check = () -> {
            assert count > 0;
        };
        check.run();
        return count;
    }

    public static void main(String[] args) {
        if (new Program().total(1) != 1) {
            throw new AssertionError();
        }
    }
}
