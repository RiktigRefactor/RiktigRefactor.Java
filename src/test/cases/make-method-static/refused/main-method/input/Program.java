public class Program {
    static class Tool {
        void /*|*/main() {
            throw new IllegalStateException();
        }
    }

    public static void main(String[] args) {
        if (args.length > 0) {
            new Tool().main();
        }
    }
}
