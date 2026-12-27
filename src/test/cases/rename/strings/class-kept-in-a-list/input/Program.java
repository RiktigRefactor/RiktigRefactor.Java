import java.util.List;

public class Program {
    public static class /*|*/Factory {}

    public static void main(String[] args) throws ReflectiveOperationException {
        List<String> names = List.of("Program$Factory");
        Class.forName(names.get(0)).getDeclaredConstructor().newInstance();
    }
}
