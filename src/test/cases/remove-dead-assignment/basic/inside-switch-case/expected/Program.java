public class Program {
    public static void main(String[] args) {
        int k = 1;
        switch (k) {
            case 1:
                break;
            default:
                throw new IllegalStateException();
        }
    }
}
