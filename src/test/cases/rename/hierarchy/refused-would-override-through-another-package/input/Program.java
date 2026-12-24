import first.Base;
import first.Leaf;

public class Program {
    public static void main(String[] args) {
        if (!Base.nameOf(new Leaf()).equals("Base")) {
            throw new AssertionError();
        }
    }
}
