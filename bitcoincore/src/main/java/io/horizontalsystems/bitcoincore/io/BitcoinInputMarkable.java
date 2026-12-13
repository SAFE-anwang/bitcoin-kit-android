package io.horizontalsystems.bitcoincore.io;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * A child class of BitcoinInput and extends its functionality.
 * @see BitcoinInput
 */
public final class BitcoinInputMarkable extends BitcoinInput {
    //Stores the length of the data byte array.
    public int count;
    /**
    @param data Byte array that is going to by read by the InputStream
    */
    public BitcoinInputMarkable(byte[] data) {
        super(new ByteArrayInputStream(data));
        this.count = data.length;
    }

    /** Bytes still unread in this message payload. */
    public int remaining() throws IOException {
        return in.available();
    }

    /**
     * Bound allocations to remaining payload bytes so a malicious varint cannot
     * force a multi-hundred-MB ByteArray from a small message.
     */
    @Override
    public byte[] readBytes(int len) throws IOException {
        if (len < 0) {
            throw new IOException("Negative length: " + len);
        }
        int remaining = remaining();
        if (len > remaining) {
            throw new IOException("Read past end: len=" + len + " remaining=" + remaining);
        }
        return super.readBytes(len);
    }

    @Override
    public String readString() throws IOException {
        long len = readVarInt();
        if (len == 0) {
            return "";
        }
        if (len < 0 || len > remaining()) {
            throw new IOException("Bad string length: " + len + " remaining=" + remaining());
        }
        return new String(readBytes((int) len), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     *Marks the InputStream
     */
    public void mark() {
        // since the readlimit for ByteArrayInputStream has no meaning set it to 0
        in.mark(0);
    }
    /**
     *Resets the InputStream
     */
    public void reset() throws IOException {
        in.reset();
    }
}
