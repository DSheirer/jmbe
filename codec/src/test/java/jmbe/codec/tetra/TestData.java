/*
 * ******************************************************************************
 * Copyright (C) 2015-2026 Dennis Sheirer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 * *****************************************************************************
 */

package jmbe.codec.tetra;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

/**
 * Test data helpers.  The expected values in the tests were produced by the ETSI EN 300 395-2 (ACELP and channel
 * coding) and 3GPP TS 26.073 (AMR) reference C code from the same pseudo random input.
 */
final class TestData
{
    private TestData()
    {
    }

    /**
     * Pseudo random bit generator (31-bit linear congruential generator, bit 16 of the state)
     */
    static final class BitGenerator
    {
        private long mState;

        BitGenerator(long seed)
        {
            mState = seed;
        }

        int next()
        {
            mState = (mState * 1103515245L + 12345L) & 0x7FFFFFFFL;
            return (int)((mState >> 16) & 1);
        }

        int[] next(int count)
        {
            int[] bits = new int[count];

            for(int x = 0; x < count; x++)
            {
                bits[x] = next();
            }

            return bits;
        }
    }

    static byte[] fromHex(String hex)
    {
        byte[] bytes = new byte[hex.length() / 2];

        for(int x = 0; x < bytes.length; x++)
        {
            bytes[x] = (byte)Integer.parseInt(hex.substring(x * 2, x * 2 + 2), 16);
        }

        return bytes;
    }

    static byte[] pack(int[] bits)
    {
        byte[] bytes = new byte[(bits.length + 7) / 8];

        for(int x = 0; x < bits.length; x++)
        {
            if(bits[x] == 1)
            {
                bytes[x / 8] |= (byte)(0x80 >> (x % 8));
            }
        }

        return bytes;
    }

    static void flip(byte[] data, int bit)
    {
        data[bit / 8] ^= (byte)(0x80 >> (bit % 8));
    }

    /**
     * Accumulates 16-bit little endian PCM samples into a CRC32
     */
    static void update(CRC32 crc, int[] samples, int count)
    {
        for(int x = 0; x < count; x++)
        {
            crc.update(samples[x] & 0xFF);
            crc.update((samples[x] >> 8) & 0xFF);
        }
    }

    /**
     * Reads a file of 16-bit little endian words.
     */
    static short[] readWords(Path path) throws IOException
    {
        ShortBuffer buffer = ByteBuffer.wrap(Files.readAllBytes(path)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        short[] words = new short[buffer.remaining()];
        buffer.get(words);
        return words;
    }

    /**
     * Directory of the ETSI EN 300 395-4 conformance test sequences (the extracted ORIGNL and AMR folders), from the
     * JMBE_TETRA_VECTORS environment variable, or null when it isn't set.
     */
    static Path getConformanceDirectory()
    {
        String directory = System.getenv("JMBE_TETRA_VECTORS");
        return directory != null && !directory.isBlank() ? Path.of(directory) : null;
    }
}
