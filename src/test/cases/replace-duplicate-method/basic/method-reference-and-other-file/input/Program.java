import java.util.List;

public class Program {
    static String /*keep:|*/shout(String text) {
        return text.toUpperCase() + "!";
    }

    static String /*|*/yell(String text) {
        return text.toUpperCase() + "!";
    }

    public static void main(String[] args) {
        List<String> result = List.of("a", "b").stream().map(Program::yell).toList();
        if (!result.equals(List.of("A!", "B!")) || !Other.call("c").equals("C!") || !shout("d").equals("D!")) {
            throw new AssertionError(result);
        }
    }
}
