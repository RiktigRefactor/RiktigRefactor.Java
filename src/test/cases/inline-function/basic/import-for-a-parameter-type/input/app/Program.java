package app;

public class Program {
    public static void main(String[] args) {
        int result = helper.Sizes./*|*/size(helper.Sizes.names()) + 1;
        if (result != 2) {
            throw new AssertionError(result);
        }
    }
}
