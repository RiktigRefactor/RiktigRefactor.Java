package shop;

import java.util.List;
import lib.Pricing;

public class Rates {
    public static int price(int qty) {
        List<Integer> values = List.of(qty, Pricing.RATE);
        return values.get(0) * values.get(1);
    }
}
