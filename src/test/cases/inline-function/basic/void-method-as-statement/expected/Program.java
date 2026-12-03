import java.util.*;

public class Program {
    static void record(int[] counter, int times) {
        for (int i = 0; i < times; i++) {
            counter[0]++;
        }
    }

    public static void main(String[] args) {
        int[] hits = new int[1];
        {
            int[] counter = hits;
            int times = 2;
            for (int i = 0; i < times; i++) {
                counter[0]++;
            }
        }
        if (hits[0] != 2) {
            throw new AssertionError(hits[0]);
        }
    }
}
