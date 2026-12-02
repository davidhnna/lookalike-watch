package dev.lookalikewatch.ct;

/** CT data that does not match the spec: truncated tiles, bad checkpoints, failed signatures. */
public class MalformedCtDataException extends RuntimeException {

    public MalformedCtDataException(String message) {
        super(message);
    }
}
