import java.security.MessageDigest;
import java.security.MessageDigestSpi;
import java.security.Provider;

public class Program {
    public static class /*|*/Answer extends MessageDigestSpi {
        @Override
        protected void engineUpdate(byte input) {}

        @Override
        protected void engineUpdate(byte[] input, int offset, int length) {}

        @Override
        protected byte[] engineDigest() {
            return new byte[] {42};
        }

        @Override
        protected void engineReset() {}
    }

    static class Answers extends Provider {
        Answers() {
            super("Answers", "1", "");
            put("MessageDigest.ANSWER", "Program$Answer");
        }
    }

    public static void main(String[] args) throws Exception {
        if (MessageDigest.getInstance("ANSWER", new Answers()).digest()[0] != 42) {
            throw new AssertionError();
        }
    }
}
