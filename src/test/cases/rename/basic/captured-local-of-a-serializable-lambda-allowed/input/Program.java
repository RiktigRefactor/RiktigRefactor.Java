import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.Supplier;

public class Program {
    interface Task extends Supplier<String>, Serializable {}

    static Task lambda(String /*|*/captured) {
        return () -> captured;
    }

    public static void main(String[] args) throws Exception {
        var bytes = new ByteArrayOutputStream();
        try (var output = new ObjectOutputStream(bytes)) {
            output.writeObject(lambda("kept"));
        }
        try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            if (!((Task) input.readObject()).get().equals("kept")) {
                throw new AssertionError();
            }
        }
    }
}
