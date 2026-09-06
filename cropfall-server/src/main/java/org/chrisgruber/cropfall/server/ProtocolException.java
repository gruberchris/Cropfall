package org.chrisgruber.cropfall.server;

/** Thrown when a wire frame violates protocol specifications or validation rules. */
public final class ProtocolException extends Exception {
    public ProtocolException(String message) {
        super(message);
    }

    public ProtocolException(String message, Throwable cause) {
        super(message, cause);
    }
}
