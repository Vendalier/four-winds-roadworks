package dev.fourwinds.roads;

/** See {@link Logger}. */
public final class LoggerFactory {
    private LoggerFactory() {}

    public static Logger getLogger(String name) { return new Logger(name); }
}
