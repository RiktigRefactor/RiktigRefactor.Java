package io.github.riktigrefactor.java;

/** A further location of a request, as a range of offsets into a file of the workspace. */
public record Place(String file, int start, int end) {}
