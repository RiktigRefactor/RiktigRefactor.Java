import java.util.*;

public class Program {
    public static void main(String[] args) throws Exception {
        int a = 1;
        int b = 0;
        var extractedResult = extracted(a, b);
        a = extractedResult.a();
        b = extractedResult.b();
        if (a != 2 || b != 4) {
            throw new AssertionError(a + " " + b);
        }
    }

    private static ExtractedResult extracted(int a, int b) {
        a++;
        b = a * 2;
        return new ExtractedResult(a, b);
    }

    private record ExtractedResult(int a, int b) {}
}
