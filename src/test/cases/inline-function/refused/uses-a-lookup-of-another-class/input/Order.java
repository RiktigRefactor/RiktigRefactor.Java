import java.lang.invoke.MethodHandles;

class Order {
    static Class<?> caller() {
        return MethodHandles.lookup().lookupClass();
    }
}
