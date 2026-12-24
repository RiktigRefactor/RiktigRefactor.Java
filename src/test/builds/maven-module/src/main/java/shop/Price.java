package shop;

import com.google.gson.Gson;

public final class Price {
    static int doubled(int amount) {
        return amount * 2;
    }

    public static String text(int[] amounts) {
        return new Gson().toJson(amounts);
    }
}
