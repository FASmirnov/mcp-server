package com.company.fas.mcp.mcp;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Wraps STDIN and notifies a callback when the MCP client closes the stream.
 * This lets the server terminate cleanly instead of blocking the JVM forever.
 */
final class EofDetectingInputStream extends FilterInputStream {

    private final Runnable onEof;
    private volatile boolean eofSeen;

    EofDetectingInputStream(InputStream delegate, Runnable onEof) {
        super(delegate);
        this.onEof = onEof;
    }

    @Override
    public int read() throws IOException {
        int result = super.read();
        checkEof(result);
        return result;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int result = super.read(buffer, offset, length);
        checkEof(result);
        return result;
    }

    private void checkEof(int result) {
        if (result == -1 && !eofSeen) {
            eofSeen = true;
            onEof.run();
        }
    }
}
