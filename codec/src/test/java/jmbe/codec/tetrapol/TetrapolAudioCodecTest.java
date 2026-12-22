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

/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package jmbe.codec.tetrapol;

import java.util.Arrays;
import java.util.Random;
import jmbe.JMBEAudioLibraryV2;
import jmbe.JMBEAudioLibraryV3;
import jmbe.frame.CorrectedAMRFrame;
import jmbe.frame.CorrectedTetrapolFrame;
import jmbe.iface.IAudioCodecV3;
import org.junit.Test;

import static org.junit.Assert.*;

public class TetrapolAudioCodecTest
{
    private static byte[] frame(int... ones)
    {
        byte[] bytes = new byte[15];
        for(int bit: ones)
        {
            bytes[bit / 8] |= (byte)(0x80 >> (bit % 8));
        }
        return bytes;
    }

    @Test
    public void libraryAndMetadata()
    {
        JMBEAudioLibraryV3 library = new JMBEAudioLibraryV3();
        assertTrue(library.supports("TETRAPOL"));
        assertFalse(new JMBEAudioLibraryV2().supports("TETRAPOL"));
        IAudioCodecV3 codec = library.getAudioConverterV3("TETRAPOL");
        assertEquals("TETRAPOL", codec.getCodecName());
        assertTrue(library.getAudioConverter("TETRAPOL") instanceof TetrapolAudioCodec);
        assertTrue(library.getAudioConverterV2("TETRAPOL") instanceof TetrapolAudioCodec);
        assertTrue(codec.getFeatures().isEmpty());
        assertFalse(codec.getAudioWithMetadata(frame()).hasMetadata());
        assertArrayEquals(new float[160], codec.getAudio(frame()), 0);
    }

    @Test
    public void msbFirstAndFrameOwnership()
    {
        byte[] packed = frame(0, 19, 20, 71, 119);
        CorrectedTetrapolFrame speech = CorrectedTetrapolFrame.fromSpeechBits(packed, false);
        Arrays.fill(packed, (byte)0);
        int[] bits = speech.getSpeechBits();
        assertEquals(120, bits.length);
        assertEquals(5, Arrays.stream(bits).sum());
        for(int bit: new int[]{0, 19, 20, 71, 119})
        {
            assertEquals(1, bits[bit]);
        }
        bits[0] = 0;
        assertEquals(1, speech.getSpeechBits()[0]);
        assertEquals(0, speech.getErrorCountTotal());
    }

    @Test
    public void firstSignedPulseOfEachSubframe()
    {
        int[] gains = {64, 84, 106};
        int[] signs = {71, 92, 118};
        int[] offsets = {0, 56, 104};
        for(int s = 0; s < 3; s++)
        {
            TetrapolAudioCodec codec = new TetrapolAudioCodec();
            float[] negative = codec.getAudio(frame(gains[s]));
            codec.reset();
            float[] positive = codec.getAudio(frame(gains[s], signs[s]));
            assertArrayEquals(new float[offsets[s]], Arrays.copyOf(positive, offsets[s]), 0);
            assertEquals(5 / 4096f, positive[offsets[s]], 0);
            assertEquals(-5 / 4096f, negative[offsets[s]], 0);
        }
    }

    @Test
    public void callHistoryAndErasure()
    {
        TetrapolAudioCodec codec = new TetrapolAudioCodec();
        byte[] data = frame(1, 2, 5, 7, 8, 13, 18, 106, 112, 119);
        CorrectedTetrapolFrame speech = CorrectedTetrapolFrame.fromSpeechBits(data, false);
        float[] first = codec.getAudio(data);
        assertFalse(Arrays.equals(first, codec.getAudio(data)));
        codec.reset();
        assertArrayEquals(first, codec.getAudioWithMetadata(speech).getAudio(), 0);
        assertArrayEquals(new float[160], codec.getAudio(CorrectedTetrapolFrame.fromSpeechBits(data, true)), 0);
        assertArrayEquals(first, codec.getAudioWithMetadata(data).getAudio(), 0);
    }

    @Test
    public void fractionalDelayAndZeroExtension()
    {
        double[] history = new double[160];
        history[0] = 8192;
        history[104] = 12345;
        assertEquals(8192, RPCELPDecoder.predict(history, 0, 0), 0);
        assertEquals(6775, RPCELPDecoder.predict(history, 0, 1), 0);
        assertEquals(3387, RPCELPDecoder.predict(history, 0, 2), 0);
        assertEquals(0, RPCELPDecoder.predict(history, 103, 1), 0);
        assertEquals(0, RPCELPDecoder.predict(history, 103, 2), 0);
    }

    @Test
    public void segmentedInverseAndQuantizers()
    {
        assertEquals(-0.5, RPCELPDecoder.reflection(-0.5), 1e-9);
        assertEquals(0.8, RPCELPDecoder.reflection(0.925), 1e-9);
        assertEquals(-0.95, RPCELPDecoder.reflection(-1.225), 1e-9);
        int[] sizes = {32, 32, 16, 16, 16, 8, 8, 8, 8, 8};
        for(int i = 0; i < sizes.length; i++)
        {
            double last = -1;
            for(int j = 0; j < sizes[i]; j++)
            {
                double r = RPCELPDecoder.reflection(EstimatedLAR.lookup(i, j));
                assertTrue(last < r && r < 1);
                last = r;
            }
        }
    }

    @Test
    public void regularPulseGrids()
    {
        //D=12, N=56. Phase 7 has five pulses. Phase 8 starts the four-pulse codes.
        double[] pulses = new double[56];
        RPCELPDecoder.addPulses(pulses, 0, 56, 1, ((7 << 5) | 0b10101) << 1, 11);
        assertEquals(11, pulses[7], 0);
        assertEquals(-11, pulses[19], 0);
        assertEquals(11, pulses[55], 0);
        pulses = new double[56];
        RPCELPDecoder.addPulses(pulses, 0, 56, 1, (256 | 0b1000) << 1, 19);
        assertEquals(19, pulses[8], 0);
        assertEquals(-19, pulses[44], 0);
        assertEquals(4, Arrays.stream(pulses).filter(x -> x != 0).count());

        pulses = new double[48];
        RPCELPDecoder.addPulses(pulses, 0, 48, 2, (48 | 0b011) << 1, 5);
        assertEquals(-5, pulses[3], 0);
        assertEquals(5, pulses[33], 0);
        RPCELPDecoder.addPulses(pulses, 0, 48, 3, 95 << 2, 7);
        assertEquals(7, pulses[47], 0);
        RPCELPDecoder.addPulses(pulses, 0, 48, 3, 96 << 2, 7);
        assertEquals(0, pulses[0], 0);
    }

    @Test
    public void damagedPayloadsStayFiniteAndBounded()
    {
        TetrapolAudioCodec codec = new TetrapolAudioCodec();
        Random random = new Random(120);
        byte[] frame = new byte[15];
        for(int n = 0; n < 1000; n++)
        {
            random.nextBytes(frame);
            for(float sample: codec.getAudio(frame))
            {
                assertTrue(sample >= -1 && sample < 1);
            }
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsShortPayload()
    {
        new TetrapolAudioCodec().getAudio(new byte[14]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnprocessedRadioFrame()
    {
        new TetrapolAudioCodec().getAudio(new byte[20]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNull()
    {
        new TetrapolAudioCodec().getAudio((byte[])null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOtherCodec()
    {
        new TetrapolAudioCodec().getAudio(CorrectedAMRFrame.fromSpeechBits(new byte[12], false));
    }
}
