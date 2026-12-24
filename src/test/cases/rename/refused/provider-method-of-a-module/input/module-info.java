module app {
    uses app.Codec;

    provides app.Codec with
            app.Program.Fast;
}
