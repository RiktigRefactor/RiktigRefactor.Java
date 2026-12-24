package items;

public interface Shown {
    default String show() {
        return "default";
    }
}
