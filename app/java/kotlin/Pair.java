package kotlin;

/** The Switch engine asks for this one class of Kotlin's library by name while it loads, and for nothing else of it. The app has no Kotlin, so here it is. */
public final class Pair {
    public final Object first, second;
    public Pair(Object first, Object second) { this.first = first; this.second = second; }
}
