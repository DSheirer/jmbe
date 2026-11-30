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
import java.nio.file.Files;
import java.nio.file.Path;
import jmbe.codec.acelp.ACELPDecoder;
import jmbe.codec.amr.AMRDecoder;
import jmbe.edac.TetraSpeechChannelDecoder;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeTrue;

/**
 * Bit exact conformance tests with the ETSI EN 300 395-4 test sequences (en_30039504v010301p0.zip).  The sequences
 * aren't distributed with JMBE: extract ORIGNL.ZIP and AMR.ZIP from the archive and set the JMBE_TETRA_VECTORS
 * environment variable to the directory that contains the ORIGNL and AMR folders.  The tests are skipped otherwise.
 *
 * The channel decoder is tested with the error free input sequence (SEQ1_72.IN) against the channel decoded reference
 * (TE1_46.CHD / TE1_48.CHD), and the speech decoders against the decoded speech reference (TE2_128.PCM).
 */
public class ConformanceTest
{
    private static Path file(String folder, String name)
    {
        Path directory = TestData.getConformanceDirectory();
        assumeTrue("JMBE_TETRA_VECTORS is not set", directory != null);
        Path path = directory.resolve(folder).resolve(name);
        assumeTrue("Missing conformance file " + path, Files.exists(path));
        return path;
    }

    @Test
    public void acelpSpeechDecoder() throws IOException
    {
        short[] input = TestData.readWords(file("ORIGNL", "TE1_46.CHD"));
        short[] expected = TestData.readWords(file("ORIGNL", "TE2_128.PCM"));
        ACELPDecoder decoder = new ACELPDecoder();
        int[] bits = new int[ACELPDecoder.FRAME_BITS];
        int[] pcm = new int[ACELPDecoder.FRAME_SAMPLES];
        int frames = input.length / 138;

        for(int frame = 0; frame < frames; frame++)
        {
            for(int x = 0; x < bits.length; x++)
            {
                bits[x] = input[frame * 138 + 1 + x];
            }

            decoder.decode(bits, input[frame * 138] != 0, pcm);

            for(int x = 0; x < pcm.length; x++)
            {
                assertEquals("frame " + frame + " sample " + x, expected[frame * 240 + x], pcm[x]);
            }
        }
    }

    @Test
    public void amrSpeechDecoder() throws IOException
    {
        short[] input = TestData.readWords(file("AMR", "TE1_48.CHD"));
        short[] expected = TestData.readWords(file("AMR", "TE2_128.PCM"));
        AMRDecoder decoder = new AMRDecoder();
        int[] bits = new int[AMRDecoder.FRAME_BITS];
        int[] pcm = new int[AMRDecoder.FRAME_SAMPLES];
        int frames = input.length / 250;

        for(int frame = 0; frame < frames; frame++)
        {
            for(int x = 0; x < bits.length; x++)
            {
                bits[x] = input[frame * 250 + 1 + x];
            }

            decoder.decode(bits, input[frame * 250] != 0, pcm);

            for(int x = 0; x < pcm.length; x++)
            {
                assertEquals("frame " + frame + " sample " + x, expected[frame * 160 + x], pcm[x]);
            }
        }
    }

    @Test
    public void acelpChannelDecoder() throws IOException
    {
        channelDecoder(TetraSpeechChannelDecoder.Codec.ACELP, file("ORIGNL", "SEQ1_72.IN"),
            file("ORIGNL", "TE1_46.CHD"), 138);
    }

    @Test
    public void amrChannelDecoder() throws IOException
    {
        channelDecoder(TetraSpeechChannelDecoder.Codec.AMR, file("AMR", "SEQ1_72.IN"), file("AMR", "TE1_48.CHD"),
            250);
    }

    private static void channelDecoder(TetraSpeechChannelDecoder.Codec codec, Path inputFile, Path expectedFile,
                                       int expectedFrameLength) throws IOException
    {
        short[] input = TestData.readWords(inputFile);
        short[] expected = TestData.readWords(expectedFile);
        int slots = input.length / TetraSpeechChannelDecoder.SLOT_BITS;
        int[] soft = new int[TetraSpeechChannelDecoder.SLOT_BITS];

        for(int slot = 0; slot < slots; slot++)
        {
            for(int x = 0; x < soft.length; x++)
            {
                soft[x] = input[slot * soft.length + x] == 1 ? -127 : 127;
            }

            TetraSpeechChannelDecoder.Result result = TetraSpeechChannelDecoder.decodeSlot(codec, soft);

            for(int frame = 0; frame < codec.getFramesPerSlot(); frame++)
            {
                int offset = (slot * codec.getFramesPerSlot() + frame) * expectedFrameLength;
                assertEquals("bad frame slot " + slot, expected[offset] != 0, result.getBadFrames()[frame]);

                for(int x = 0; x < codec.getFrameBits(); x++)
                {
                    assertEquals("slot " + slot + " frame " + frame + " bit " + x, expected[offset + 1 + x],
                        result.getFrames()[frame][x]);
                }
            }
        }
    }
}
