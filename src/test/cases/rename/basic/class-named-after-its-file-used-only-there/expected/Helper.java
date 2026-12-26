class Tool {
    Tool next;
}

class Chain {
    static int length() {
        Tool first = new Tool();
        first.next = new Tool();
        return first.next.next == null ? 2 : 3;
    }
}
