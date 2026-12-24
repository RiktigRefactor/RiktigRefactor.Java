module shop {
    exports shop;

    provides shop.Greeter with
            shop.EnglishGreeter.Polite;
}
