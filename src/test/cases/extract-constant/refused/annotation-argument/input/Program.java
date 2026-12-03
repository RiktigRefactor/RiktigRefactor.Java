@interface Marker {
    int value();
}

public class Program {
    @Marker(/*[*/7/*]*/)
    static int helper() {
        return 1;
    }

    public static void main(String[] args) {
        if (helper() != 1) {
            throw new AssertionError(1);
        }
    }
}
