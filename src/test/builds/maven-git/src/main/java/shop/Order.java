package shop;

public class Order {
    private final int price;

    public Order(int price) {
        this.price = price;
    }

    public int total(int count) {
        return price * count;
    }
}
