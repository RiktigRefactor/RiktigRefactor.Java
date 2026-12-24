import first.Base;
import first.Leaf;
import second.Middle;

public class Program {
    public static void main(String[] args) {
        String all = Base.nameOf(new Base()) + Base.nameOf(new Middle()) + Base.nameOf(new Leaf());
        if (!all.equals("BaseBaseLeaf")) {
            throw new AssertionError(all);
        }
    }
}
