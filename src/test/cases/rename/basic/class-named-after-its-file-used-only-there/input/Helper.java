class /*|*/Helper {
    Helper next;
}

class Chain {
    static int length() {
        Helper first = new Helper();
        first.next = new Helper();
        return first.next.next == null ? 2 : 3;
    }
}
