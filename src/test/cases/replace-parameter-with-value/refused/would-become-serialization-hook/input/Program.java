import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

public class Program {
    static class Box implements Serializable {
        Object readResolve(int /*|*/level) {
            return "level " + level;
        }
    }

    public static void main(String[] args) throws Exception {
        var bytes = new ByteArrayOutputStream();
        new ObjectOutputStream(bytes).writeObject(new Box());
        Object read = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray())).readObject();
        if (!(read instanceof Box) || !new Box().readResolve(1).equals("level 1")) {
            throw new AssertionError();
        }
    }
}
