package app;

public class Program {
    public static class Fast implements Codec {
        public static Codec /*|*/provider() {
            return new Fast();
        }
    }

    public static void main(String[] args) {
        if (Fast.provider() == null) {
            throw new AssertionError();
        }
    }
}
