package dev.leftbehind.client.beatbox;

/** One note of a tune: its pitch (60 is middle C, 0 is silence) and when it starts and ends, in seconds. */
record Note(int pitch, double start, double end) {
    double length() {
        return end - start;
    }
}
