import java.io.ObjectInputFilter;

public class Program {
    record /*|*/Data(int value) {}

    public static void main(String[] args) {
        var filter = ObjectInputFilter.Config.createFilter("Program$Data;!*");
        if (!filter.toString().contains(new Data(1).getClass().getName())) {
            throw new AssertionError();
        }
    }
}
