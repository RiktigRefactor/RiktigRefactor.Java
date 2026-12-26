import java.beans.ConstructorProperties;
import java.beans.XMLDecoder;
import java.beans.XMLEncoder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

public class Program {
    public static class Person {
        private final String called;

        @ConstructorProperties("name")
        public Person(String called) {
            this.called = called;
        }

        public String /*|*/getName() {
            return called;
        }
    }

    public static void main(String[] args) {
        Thread.currentThread().setContextClassLoader(Program.class.getClassLoader());
        var bytes = new ByteArrayOutputStream();
        try (var encoder = new XMLEncoder(bytes)) {
            encoder.setExceptionListener(e -> {});
            encoder.writeObject(new Person("Ada"));
        }
        Object read;
        try (var decoder = new XMLDecoder(new ByteArrayInputStream(bytes.toByteArray()))) {
            decoder.setExceptionListener(e -> {});
            read = decoder.readObject();
        }
        if (!((Person) read).getName().equals("Ada")) {
            throw new AssertionError();
        }
    }
}
