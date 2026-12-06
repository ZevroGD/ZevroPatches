package app.template.patches.chatgpt;

import java.util.Arrays;

// Minimal zstd frame reader and writer, with no dependencies.
//
// The reader handles everything a normal zstd frame can contain (raw, RLE and compressed blocks, Huffman and FSE
// coded literals and sequences). The writer only stores data in raw blocks, which every zstd decoder accepts.
// Checked against the reference decoder on all 114 modules of ChatGPT 1.2026.335 and on generated samples.
public final class Zstd {
    private Zstd() {}

    private static final int MAGIC = 0xFD2FB528;

    // region tables
    private static final int[] LL_BASE = {
        0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 18, 20, 22, 24, 28, 32, 40, 48, 64, 128, 256, 512,
        1024, 2048, 4096, 8192, 16384, 32768, 65536,
    };
    private static final int[] LL_BITS = {
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 3, 3, 4, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15,
        16,
    };
    private static final int[] ML_BASE = {
        3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31,
        32, 33, 34, 35, 37, 39, 41, 43, 47, 51, 59, 67, 83, 99, 131, 259, 515, 1027, 2051, 4099, 8195, 16387, 32771,
        65539,
    };
    private static final int[] ML_BITS = {
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2,
        2, 3, 3, 4, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16,
    };
    private static final short[] LL_DEFAULT = {
        4, 3, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 1, 1, 1,
        2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 2, 1, 1, 1, 1, 1,
        -1, -1, -1, -1,
    };
    private static final short[] ML_DEFAULT = {
        1, 4, 3, 2, 2, 2, 2, 2,
        2, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 1, -1, -1,
        -1, -1, -1, -1, -1,
    };
    private static final short[] OF_DEFAULT = {
        1, 1, 1, 1, 1, 1, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, -1, -1, -1, -1, -1,
    };
    static {
        if (LL_BASE.length != 36 || LL_BITS.length != 36 || ML_BASE.length != 53 || ML_BITS.length != 53
            || LL_DEFAULT.length != 36 || ML_DEFAULT.length != 53 || OF_DEFAULT.length != 29
        ) throw new IllegalStateException("zstd table sizes");
    }
    // endregion

    // region bit readers
    // Little endian bit reader that moves forward through a byte range.
    private static final class Fwd {
        final byte[] b;
        final int from;
        long bitPos;

        Fwd(byte[] b, int from) {
            this.b = b;
            this.from = from;
        }

        int read(int n) {
            int v = 0;
            for (int i = 0; i < n; i++) {
                long p = bitPos + i;
                int idx = from + (int) (p >> 3);
                int bit = idx < b.length ? (b[idx] >> (p & 7)) & 1 : 0;
                v |= bit << i;
            }
            bitPos += n;
            return v;
        }

        int peek(int n) {
            long save = bitPos;
            int v = read(n);
            bitPos = save;
            return v;
        }

        int bytesUsed() {
            return (int) ((bitPos + 7) >> 3);
        }
    }

    // Bit reader that starts at the end marker of a byte range and moves toward its start.
    private static final class Rev {
        final byte[] b;
        final int from;
        long bitsLeft;

        Rev(byte[] b, int from, int to) {
            this.b = b;
            this.from = from;
            if (to <= from) throw new IllegalStateException("empty bitstream");
            int last = b[to - 1] & 0xFF;
            if (last == 0) throw new IllegalStateException("bitstream end marker missing");
            bitsLeft = (long) (to - from) * 8 - (Integer.numberOfLeadingZeros(last) - 24) - 1;
        }

        int peek(int n) {
            if (n == 0) return 0;
            long pos = bitsLeft - n;
            int v = 0;
            for (int i = 0; i < n; i++) {
                long p = pos + i;
                if (p < 0) continue;
                int bit = (b[from + (int) (p >> 3)] >> (p & 7)) & 1;
                v |= bit << i;
            }
            return v;
        }

        int read(int n) {
            int v = peek(n);
            bitsLeft -= n;
            return v;
        }

        void skip(int n) {
            bitsLeft -= n;
        }

        boolean overflowed() {
            return bitsLeft < 0;
        }
    }
    // endregion

    // region FSE
    private static final class Fse {
        int accLog;
        int[] symbol;
        int[] nbBits;
        int[] base;
    }

    private static int highBit(int v) {
        return 31 - Integer.numberOfLeadingZeros(v);
    }

    private static Fse buildFse(short[] norm, int count, int accLog) {
        int size = 1 << accLog;
        Fse t = new Fse();
        t.accLog = accLog;
        t.symbol = new int[size];
        t.nbBits = new int[size];
        t.base = new int[size];
        int[] next = new int[count];
        int high = size - 1;
        for (int s = 0; s < count; s++) {
            if (norm[s] == -1) {
                t.symbol[high--] = s;
                next[s] = 1;
            } else {
                next[s] = norm[s];
            }
        }
        int step = (size >> 1) + (size >> 3) + 3;
        int mask = size - 1;
        int pos = 0;
        for (int s = 0; s < count; s++) {
            for (int i = 0; i < norm[s]; i++) {
                t.symbol[pos] = s;
                pos = (pos + step) & mask;
                while (pos > high) pos = (pos + step) & mask;
            }
        }
        for (int i = 0; i < size; i++) {
            int s = t.symbol[i];
            int n = next[s]++;
            int nb = accLog - highBit(n);
            t.nbBits[i] = nb;
            t.base[i] = (n << nb) - size;
        }
        return t;
    }

    private static Fse rleFse(int sym) {
        Fse t = new Fse();
        t.accLog = 0;
        t.symbol = new int[] {sym};
        t.nbBits = new int[] {0};
        t.base = new int[] {0};
        return t;
    }

    // Reads an FSE table description. Returns the table and sets {@code used[0]} to the bytes it occupied.
    private static Fse readFse(byte[] b, int pos, int maxSymbol, int maxAccLog, int[] used) {
        Fwd r = new Fwd(b, pos);
        int accLog = r.read(4) + 5;
        if (accLog > maxAccLog) throw new IllegalStateException("FSE accuracy log too large");
        short[] norm = new short[maxSymbol + 1];
        int remaining = (1 << accLog) + 1;
        int threshold = 1 << accLog;
        int nbBits = accLog + 1;
        int symbol = 0;
        while (remaining > 1 && symbol <= maxSymbol) {
            int max = (2 * threshold - 1) - remaining;
            int count;
            int low = r.peek(nbBits - 1);
            if (low < max) {
                count = low;
                r.read(nbBits - 1);
            } else {
                count = r.peek(nbBits) & (2 * threshold - 1);
                if (count >= threshold) count -= max;
                r.read(nbBits);
            }
            count--;
            remaining -= count < 0 ? -count : count;
            norm[symbol++] = (short) count;
            if (count == 0) {
                int rep;
                do {
                    rep = r.read(2);
                    symbol += rep;
                } while (rep == 3);
            }
            while (remaining < threshold) {
                nbBits--;
                threshold >>= 1;
            }
        }
        if (remaining != 1) throw new IllegalStateException("bad FSE table");
        used[0] = r.bytesUsed();
        return buildFse(norm, symbol, accLog);
    }
    // endregion

    // region Huffman
    private static final class Huf {
        int maxBits;
        int[] symbol;
        int[] nb;
    }

    private static Huf readHuf(byte[] b, int pos, int[] used) {
        int hb = b[pos] & 0xFF;
        int[] w = new int[256];
        int n;
        if (hb >= 128) {
            n = hb - 127;
            for (int i = 0; i < n; i++) {
                int byteVal = b[pos + 1 + (i >> 1)] & 0xFF;
                w[i] = (i & 1) == 0 ? byteVal >> 4 : byteVal & 15;
            }
            used[0] = 1 + (n + 1) / 2;
        } else {
            int[] u = new int[1];
            Fse t = readFse(b, pos + 1, 255, 6, u);
            int start = pos + 1 + u[0];
            int end = pos + 1 + hb;
            Rev r = new Rev(b, start, end);
            int s1 = r.read(t.accLog);
            int s2 = r.read(t.accLog);
            n = 0;
            while (true) {
                if (n >= 255) throw new IllegalStateException("too many Huffman weights");
                w[n++] = t.symbol[s1];
                s1 = t.base[s1] + r.read(t.nbBits[s1]);
                if (r.overflowed()) {
                    w[n++] = t.symbol[s2];
                    break;
                }
                w[n++] = t.symbol[s2];
                s2 = t.base[s2] + r.read(t.nbBits[s2]);
                if (r.overflowed()) {
                    w[n++] = t.symbol[s1];
                    break;
                }
            }
            used[0] = 1 + hb;
        }
        int sum = 0;
        for (int i = 0; i < n; i++) if (w[i] > 0) sum += 1 << (w[i] - 1);
        int maxBits = highBit(sum) + 1;
        int rest = (1 << maxBits) - sum;
        if (rest <= 0 || (rest & (rest - 1)) != 0) throw new IllegalStateException("bad Huffman weights");
        w[n] = highBit(rest) + 1;
        n++;
        Huf h = new Huf();
        h.maxBits = maxBits;
        h.symbol = new int[1 << maxBits];
        h.nb = new int[1 << maxBits];
        int idx = 0;
        for (int weight = 1; weight <= maxBits; weight++) {
            for (int s = 0; s < n; s++) {
                if (w[s] != weight) continue;
                int len = 1 << (weight - 1);
                int bits = maxBits + 1 - weight;
                for (int k = 0; k < len; k++) {
                    h.symbol[idx] = s;
                    h.nb[idx] = bits;
                    idx++;
                }
            }
        }
        if (idx != (1 << maxBits)) throw new IllegalStateException("bad Huffman table");
        return h;
    }

    private static void huffStream(Huf h, byte[] b, int from, int to, byte[] out, int outPos, int count) {
        Rev r = new Rev(b, from, to);
        for (int i = 0; i < count; i++) {
            int code = r.peek(h.maxBits);
            out[outPos + i] = (byte) h.symbol[code];
            r.skip(h.nb[code]);
        }
    }
    // endregion

    // region decoder
    private static final class State {
        byte[] out;
        int outLen;
        Huf huf;
        Fse ll;
        Fse of;
        Fse ml;
        int[] rep = {1, 4, 8};

        void ensure(int extra) {
            if (outLen + extra > out.length) {
                out = Arrays.copyOf(out, Math.max(out.length * 2, outLen + extra));
            }
        }
    }

    // Decompresses data made of one or more zstd frames.
    public static byte[] decompress(byte[] in) {
        State st = new State();
        st.out = new byte[Math.max(1024, in.length * 4)];
        int pos = 0;
        while (pos < in.length) {
            int magic = le32(in, pos);
            if ((magic & 0xFFFFFFF0) == 0x184D2A50) {
                pos += 8 + le32(in, pos + 4);
                continue;
            }
            if (magic != MAGIC) throw new IllegalStateException("not a zstd frame");
            pos = frame(in, pos + 4, st);
        }
        return Arrays.copyOf(st.out, st.outLen);
    }

    private static int le32(byte[] b, int p) {
        return (b[p] & 0xFF) | (b[p + 1] & 0xFF) << 8 | (b[p + 2] & 0xFF) << 16 | (b[p + 3] & 0xFF) << 24;
    }

    private static int frame(byte[] in, int pos, State st) {
        int fhd = in[pos++] & 0xFF;
        int fcsFlag = fhd >> 6;
        boolean single = (fhd & 0x20) != 0;
        boolean checksum = (fhd & 0x04) != 0;
        int dictFlag = fhd & 3;
        if (!single) pos++;
        pos += dictFlag == 0 ? 0 : dictFlag == 1 ? 1 : dictFlag == 2 ? 2 : 4;
        long contentSize = -1;
        if (fcsFlag == 0 && single) {
            contentSize = in[pos] & 0xFF;
            pos += 1;
        } else if (fcsFlag == 1) {
            contentSize = ((in[pos] & 0xFF) | (in[pos + 1] & 0xFF) << 8) + 256;
            pos += 2;
        } else if (fcsFlag == 2) {
            contentSize = le32(in, pos) & 0xFFFFFFFFL;
            pos += 4;
        } else if (fcsFlag == 3) {
            contentSize = le32(in, pos) & 0xFFFFFFFFL;
            pos += 8;
        }
        if (contentSize > 0 && contentSize < Integer.MAX_VALUE - 16) st.ensure((int) contentSize);
        st.huf = null;
        st.ll = null;
        st.of = null;
        st.ml = null;
        st.rep = new int[] {1, 4, 8};
        int frameStart = st.outLen;
        while (true) {
            int bh = (in[pos] & 0xFF) | (in[pos + 1] & 0xFF) << 8 | (in[pos + 2] & 0xFF) << 16;
            pos += 3;
            boolean last = (bh & 1) != 0;
            int type = (bh >> 1) & 3;
            int size = bh >> 3;
            if (type == 0) {
                st.ensure(size);
                System.arraycopy(in, pos, st.out, st.outLen, size);
                st.outLen += size;
                pos += size;
            } else if (type == 1) {
                st.ensure(size);
                Arrays.fill(st.out, st.outLen, st.outLen + size, in[pos]);
                st.outLen += size;
                pos += 1;
            } else if (type == 2) {
                compressedBlock(in, pos, pos + size, st, frameStart);
                pos += size;
            } else {
                throw new IllegalStateException("reserved block type");
            }
            if (last) break;
        }
        if (checksum) pos += 4;
        return pos;
    }

    private static void compressedBlock(byte[] in, int pos, int end, State st, int frameStart) {
        int b0 = in[pos] & 0xFF;
        int type = b0 & 3;
        int sf = (b0 >> 2) & 3;
        byte[] lit;
        int regen;
        if (type == 0 || type == 1) {
            int hdr;
            if (sf == 0 || sf == 2) {
                regen = b0 >> 3;
                hdr = 1;
            } else if (sf == 1) {
                regen = (b0 >> 4) | (in[pos + 1] & 0xFF) << 4;
                hdr = 2;
            } else {
                regen = (b0 >> 4) | (in[pos + 1] & 0xFF) << 4 | (in[pos + 2] & 0xFF) << 12;
                hdr = 3;
            }
            lit = new byte[regen];
            if (type == 0) System.arraycopy(in, pos + hdr, lit, 0, regen);
            else Arrays.fill(lit, in[pos + hdr]);
            pos += hdr + (type == 0 ? regen : 1);
        } else {
            int comp;
            int hdr;
            int b1 = in[pos + 1] & 0xFF;
            int b2 = in[pos + 2] & 0xFF;
            int streams = sf == 0 ? 1 : 4;
            if (sf <= 1) {
                regen = (b0 >> 4) | (b1 & 0x3F) << 4;
                comp = (b1 >> 6) | b2 << 2;
                hdr = 3;
            } else if (sf == 2) {
                int b3 = in[pos + 3] & 0xFF;
                regen = (b0 >> 4) | b1 << 4 | (b2 & 3) << 12;
                comp = (b2 >> 2) | b3 << 6;
                hdr = 4;
            } else {
                int b3 = in[pos + 3] & 0xFF;
                int b4 = in[pos + 4] & 0xFF;
                regen = (b0 >> 4) | b1 << 4 | (b2 & 0x3F) << 12;
                comp = (b2 >> 6) | b3 << 2 | b4 << 10;
                hdr = 5;
            }
            int p = pos + hdr;
            int litEnd = p + comp;
            if (type == 2) {
                int[] u = new int[1];
                st.huf = readHuf(in, p, u);
                p += u[0];
            } else if (st.huf == null) {
                throw new IllegalStateException("missing Huffman table");
            }
            lit = new byte[regen];
            if (streams == 1) {
                huffStream(st.huf, in, p, litEnd, lit, 0, regen);
            } else {
                int s1 = (in[p] & 0xFF) | (in[p + 1] & 0xFF) << 8;
                int s2 = (in[p + 2] & 0xFF) | (in[p + 3] & 0xFF) << 8;
                int s3 = (in[p + 4] & 0xFF) | (in[p + 5] & 0xFF) << 8;
                int q = p + 6;
                int part = (regen + 3) / 4;
                int c4 = regen - 3 * part;
                huffStream(st.huf, in, q, q + s1, lit, 0, part);
                huffStream(st.huf, in, q + s1, q + s1 + s2, lit, part, part);
                huffStream(st.huf, in, q + s1 + s2, q + s1 + s2 + s3, lit, 2 * part, part);
                huffStream(st.huf, in, q + s1 + s2 + s3, litEnd, lit, 3 * part, c4);
            }
            pos = litEnd;
        }

        // sequences
        int nb = in[pos++] & 0xFF;
        if (nb == 0) {
            st.ensure(lit.length);
            System.arraycopy(lit, 0, st.out, st.outLen, lit.length);
            st.outLen += lit.length;
            return;
        }
        if (nb >= 128) {
            if (nb < 255) {
                nb = ((nb - 128) << 8) + (in[pos++] & 0xFF);
            } else {
                nb = (in[pos] & 0xFF) + ((in[pos + 1] & 0xFF) << 8) + 0x7F00;
                pos += 2;
            }
        }
        int modes = in[pos++] & 0xFF;
        int[] u = new int[1];
        st.ll = table(modes >> 6, in, pos, 35, 9, LL_DEFAULT, 6, st.ll, u);
        pos += u[0];
        st.of = table((modes >> 4) & 3, in, pos, 31, 8, OF_DEFAULT, 5, st.of, u);
        pos += u[0];
        st.ml = table((modes >> 2) & 3, in, pos, 52, 9, ML_DEFAULT, 6, st.ml, u);
        pos += u[0];

        Rev r = new Rev(in, pos, end);
        int lls = r.read(st.ll.accLog);
        int ofs = r.read(st.of.accLog);
        int mls = r.read(st.ml.accLog);
        int litPos = 0;
        for (int i = 0; i < nb; i++) {
            int ofCode = st.of.symbol[ofs];
            int mlCode = st.ml.symbol[mls];
            int llCode = st.ll.symbol[lls];
            int offsetValue = (1 << ofCode) + r.read(ofCode);
            int matchLen = ML_BASE[mlCode] + r.read(ML_BITS[mlCode]);
            int litLen = LL_BASE[llCode] + r.read(LL_BITS[llCode]);
            if (i != nb - 1) {
                lls = st.ll.base[lls] + r.read(st.ll.nbBits[lls]);
                mls = st.ml.base[mls] + r.read(st.ml.nbBits[mls]);
                ofs = st.of.base[ofs] + r.read(st.of.nbBits[ofs]);
            }
            int offset;
            if (offsetValue > 3) {
                offset = offsetValue - 3;
                st.rep[2] = st.rep[1];
                st.rep[1] = st.rep[0];
                st.rep[0] = offset;
            } else {
                int idx = offsetValue - 1 + (litLen == 0 ? 1 : 0);
                if (idx == 0) {
                    offset = st.rep[0];
                } else {
                    offset = idx == 3 ? st.rep[0] - 1 : st.rep[idx];
                    if (idx >= 2) st.rep[2] = st.rep[1];
                    st.rep[1] = st.rep[0];
                    st.rep[0] = offset;
                }
            }
            st.ensure(litLen + matchLen);
            System.arraycopy(lit, litPos, st.out, st.outLen, litLen);
            litPos += litLen;
            st.outLen += litLen;
            int from = st.outLen - offset;
            if (offset <= 0 || from < frameStart) throw new IllegalStateException("bad match offset");
            for (int k = 0; k < matchLen; k++) st.out[st.outLen + k] = st.out[from + k];
            st.outLen += matchLen;
        }
        int rest = lit.length - litPos;
        st.ensure(rest);
        System.arraycopy(lit, litPos, st.out, st.outLen, rest);
        st.outLen += rest;
    }

    private static Fse table(int mode, byte[] in, int pos, int maxSym, int maxLog, short[] def, int defLog, Fse prev, int[] used) {
        used[0] = 0;
        if (mode == 0) return buildFse(def, def.length, defLog);
        if (mode == 1) {
            used[0] = 1;
            return rleFse(in[pos] & 0xFF);
        }
        if (mode == 3) {
            if (prev == null) throw new IllegalStateException("missing previous FSE table");
            return prev;
        }
        return readFse(in, pos, maxSym, maxLog, used);
    }
    // endregion

    // Wraps data in a single zstd frame made of raw blocks.
    public static byte[] storeRaw(byte[] data) {
        int blocks = Math.max(1, (data.length + 131071) / 131072);
        byte[] out = new byte[4 + 5 + blocks * 3 + data.length];
        int p = 0;
        out[p++] = (byte) 0x28;
        out[p++] = (byte) 0xB5;
        out[p++] = (byte) 0x2F;
        out[p++] = (byte) 0xFD;
        out[p++] = (byte) 0xA0; // single segment, 4 byte content size
        long n = data.length;
        out[p++] = (byte) n;
        out[p++] = (byte) (n >> 8);
        out[p++] = (byte) (n >> 16);
        out[p++] = (byte) (n >> 24);
        int off = 0;
        for (int i = 0; i < blocks; i++) {
            int len = Math.min(131072, data.length - off);
            int hdr = ((i == blocks - 1) ? 1 : 0) | (len << 3);
            out[p++] = (byte) hdr;
            out[p++] = (byte) (hdr >> 8);
            out[p++] = (byte) (hdr >> 16);
            System.arraycopy(data, off, out, p, len);
            p += len;
            off += len;
        }
        return out;
    }
}
