import java.io.*;

public class Program {
    static Object made;

    void make() {
        build();
    }

    private void build() {
        Serializable value = new Serializable() {};
        made = value;
    }

    public static void main(String[] args) throws IOException {
        new Program().make();
        boolean wroteTheEnclosingInstance = false;
        try {
            new ObjectOutputStream(new ByteArrayOutputStream()).writeObject(made);
        } catch (NotSerializableException e) {
            wroteTheEnclosingInstance = e.getMessage().equals("Program");
        }
        if (!wroteTheEnclosingInstance) {
            throw new AssertionError("the anonymous class no longer has an enclosing instance");
        }
    }
}
