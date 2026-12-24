import java.io.ObjectStreamClass;
import java.io.Serializable;

public class Program {
    static Object counter(int /*|*/count) {
        return new Serializable() {
            @Override
            public String toString() {
                return "" + count;
            }
        };
    }

    public static void main(String[] args) {
        if (!counter(1).toString().equals("1") || ObjectStreamClass.lookup(counter(1).getClass()) == null) {
            throw new AssertionError();
        }
    }
}
