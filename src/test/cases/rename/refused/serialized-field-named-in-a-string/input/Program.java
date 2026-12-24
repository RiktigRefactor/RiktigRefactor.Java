import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

public class Program {
    static class Counter implements Serializable {
        private static final long serialVersionUID = 1L;
        int /*|*/count = 5;

        private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            count = in.readFields().get("count", 0);
        }
    }

    public static void main(String[] args) throws Exception {
        var bytes = new ByteArrayOutputStream();
        new ObjectOutputStream(bytes).writeObject(new Counter());
        var in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())) {
            @Override
            protected Class<?> resolveClass(java.io.ObjectStreamClass type) {
                return Counter.class;
            }
        };
        if (((Counter) in.readObject()).count != 5) {
            throw new AssertionError();
        }
    }
}
