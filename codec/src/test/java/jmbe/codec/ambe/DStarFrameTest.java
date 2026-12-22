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

package jmbe.codec.ambe;

import java.util.HexFormat;
import java.util.Random;
import jmbe.JMBEAudioLibrary;
import jmbe.JMBEAudioLibraryV2;
import jmbe.JMBEAudioLibraryV3;
import jmbe.binary.BinaryFrame;
import jmbe.codec.FrameType;
import jmbe.codec.ambe.tone.Tone;
import jmbe.edac.Golay23;
import jmbe.frame.CorrectedAMBEFrame;
import jmbe.frame.CorrectedDStarFrame;
import jmbe.iface.IAudioCodecV3;
import jmbe.iface.IAudioWithMetadata;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * D-STAR AMBE 3600 x 2400 frame, parameter and audio tests
 */
public class DStarFrameTest
{
    //The null (silence) voice frame that D-STAR gateways and hotspots transmit
    private static final byte[] NULL_FRAME = HexFormat.of().parseHex("9E8D3288261A3F61E8");

    //Over-the-air bit index for each vector bit, most significant bit first
    private static final int[] VECTOR_C0 = {7, 1, 11, 21, 31, 25, 35, 45, 55, 49, 59, 69, 6, 0, 10, 20, 30, 24, 34, 44,
        54, 48, 58, 68};
    private static final int[] VECTOR_C1 = {5, 15, 9, 19, 29, 39, 33, 43, 53, 63, 57, 67, 4, 14, 8, 18, 28, 38, 32, 42,
        52, 62, 56};
    private static final int[] VECTOR_C2 = {66, 3, 13, 23, 17, 27, 37, 47, 41, 51, 61};
    private static final int[] VECTOR_C3 = {71, 65, 2, 12, 22, 16, 26, 36, 46, 40, 50, 60, 70, 64};

    @After
    public void restoreChipResponse()
    {
        AMBEChipResponse.setEnabled(true);
    }

    @Test
    public void nullFrameIsErrorFreeSilence()
    {
        DStarFrame frame = new DStarFrame(NULL_FRAME);
        assertArrayEquals(new int[]{0, 0}, frame.getErrors());
        assertEquals(FrameType.SILENCE, frame.getFrameType());
        assertEquals(124, frame.getB()[0]);
        assertEquals(0, frame.getB()[1]);
        assertArrayEquals(NULL_FRAME, encode(frame.getB()));

        DStarAudioCodec codec = new DStarAudioCodec();
        codec.setFeature(DStarAudioCodec.FEATURE_AUTOMATIC_GAIN_CONTROL, false);

        for(int x = 0; x < 20; x++)
        {
            float[] audio = codec.getAudio(NULL_FRAME);
            assertEquals(160, audio.length);
            assertTrue("Silence RMS: " + rms(audio), rms(audio) < 0.001);
        }
    }

    @Test
    public void parametersSurviveRoundTripWithBitErrors()
    {
        Random random = new Random(83);

        for(int x = 0; x < 5000; x++)
        {
            int[] b = {random.nextInt(125), random.nextInt(16), random.nextInt(64), random.nextInt(512),
                random.nextInt(128), random.nextInt(16), random.nextInt(16), random.nextInt(16), random.nextInt(8) << 1};
            byte[] data = encode(b);
            assertArrayEquals(b, new DStarFrame(data).getB());

            //Up to 3 bit errors in each of the protected vectors are correctable
            flip(data, VECTOR_C0, random.nextInt(8));
            flip(data, VECTOR_C0, 8 + random.nextInt(8));
            flip(data, VECTOR_C1, random.nextInt(8));
            flip(data, VECTOR_C1, 8 + random.nextInt(8));
            flip(data, VECTOR_C1, 16 + random.nextInt(7));
            DStarFrame corrected = new DStarFrame(data);
            assertArrayEquals(b, corrected.getB());
            assertArrayEquals(new int[]{2, 3}, corrected.getErrors());
        }
    }

    @Test
    public void fundamentalFrequencies()
    {
        for(int value = 0; value < 124; value++)
        {
            DStarFundamentalFrequency frequency = DStarFundamentalFrequency.fromValue(value);
            assertEquals(FrameType.VOICE, frequency.getFrameType());
            assertTrue(9 <= frequency.getL() && frequency.getL() <= 56);
            assertTrue(value < 2 || frequency.getL() * frequency.getFrequency() <= 0.9254 * Math.PI);
        }

        //DVSI AMBE-3000 measured pitch for b0 = 30 and b0 = 107, in units of 2^-19 cycles per sample
        assertEquals(17421, steps(30), 12);
        assertEquals(5452, steps(107), 4);
        assertEquals(FrameType.SILENCE, DStarFundamentalFrequency.fromValue(124).getFrameType());
        assertEquals(FrameType.ERASURE, DStarFundamentalFrequency.fromValue(125).getFrameType());
        assertEquals(FrameType.TONE, DStarFundamentalFrequency.fromValue(126).getFrameType());
        assertEquals(FrameType.ERASURE, DStarFundamentalFrequency.fromValue(127).getFrameType());
    }

    @Test
    public void voicedFramesHavePitchPeriodicity()
    {
        int[] b = {60, 15, 30, 200, 60, 6, 3, 8, 10};
        DStarAudioCodec codec = new DStarAudioCodec();
        codec.setFeature(DStarAudioCodec.FEATURE_AUTOMATIC_GAIN_CONTROL, false);
        float[] audio = new float[1600];

        for(int x = 0; x < 20; x++)
        {
            float[] samples = codec.getAudio(encode(b));

            if(x >= 10)
            {
                System.arraycopy(samples, 0, audio, (x - 10) * 160, 160);
            }
        }

        double frequency = DStarFundamentalFrequency.fromValue(60).getFrequency() / (2.0 * Math.PI);
        int bestLag = 0;
        double best = 0;

        for(int lag = 30; lag < 75; lag++)
        {
            double correlation = 0;

            for(int x = 0; x + 75 < audio.length; x++)
            {
                correlation += audio[x] * audio[x + lag];
            }

            if(correlation > best)
            {
                best = correlation;
                bestLag = lag;
            }
        }

        assertTrue("RMS: " + rms(audio), rms(audio) > 0.001);
        assertEquals(1.0 / frequency, bestLag, 1.0);
    }

    @Test
    public void gainIsIndependentOfPreviousFrame()
    {
        int[] b = {60, 15, 40, 200, 60, 6, 3, 8, 10};
        AMBEModelParameters first = new DStarFrame(encode(b)).getVoiceParameters(new DStarModelParameters());
        AMBEModelParameters second = new DStarFrame(encode(b)).getVoiceParameters(first);
        assertEquals(2.0f * 3.407471f - 0.09f, first.getGain(), 0.0001f);
        assertEquals(first.getGain(), second.getGain(), 0.0f);
    }

    @Test
    public void invalidFramesRepeatThenMute()
    {
        verifyInvalidFramesRepeatThenMute(true);
        verifyInvalidFramesRepeatThenMute(false);
    }

    private static void verifyInvalidFramesRepeatThenMute(boolean chipResponse)
    {
        AMBEChipResponse.setEnabled(chipResponse);
        int[] voice = {60, 15, 40, 200, 60, 6, 3, 8, 10};
        int[] invalid = {127, 0, 0, 0, 0, 0, 0, 0, 0};
        AMBEModelParameters previous = new DStarFrame(encode(voice)).getVoiceParameters(new DStarModelParameters());
        float[] amplitudes = previous.getSpectralAmplitudes();

        for(int x = 1; x <= 4; x++)
        {
            AMBEModelParameters repeat = new DStarFrame(encode(invalid)).getVoiceParameters(previous);
            assertEquals(x, repeat.getRepeatCount());
            assertEquals(x == 4, repeat.isMaxFrameRepeat());
            assertFalse(repeat.isErasureFrame());
            assertEquals(DStarFundamentalFrequency.fromValue(60), repeat.getMBEFundamentalFrequency());
            assertArrayEquals(amplitudes, repeat.getSpectralAmplitudes(), 0.0f);
            previous = repeat;
        }

        DStarAudioCodec codec = new DStarAudioCodec();
        codec.getAudio(encode(voice));

        for(int x = 0; x < 10; x++)
        {
            assertEquals(160, codec.getAudio(encode(invalid)).length);
        }

        //Silence is valid and restores decoding
        AMBEModelParameters silence = new DStarFrame(NULL_FRAME).getVoiceParameters(previous);
        assertEquals(0, silence.getRepeatCount());
        assertEquals(FrameType.SILENCE, silence.getFrameType());
    }

    @Test
    public void sustainedErrorsMute()
    {
        //The AMBE-3000 mutes 4 errors per frame after 193 frames and never mutes 3 errors per frame
        assertEquals(193, framesUntilMuted(4), 2);
        assertEquals(-1, framesUntilMuted(3));
    }

    private static int framesUntilMuted(int errorsPerFrame)
    {
        byte[] data = encode(new int[]{60, 15, 40, 200, 60, 6, 3, 8, 10});

        for(int x = 0; x < errorsPerFrame; x++)
        {
            flip(data, x < 2 ? VECTOR_C0 : VECTOR_C1, x);
        }

        AMBEModelParameters previous = new DStarModelParameters();

        for(int frame = 1; frame <= 1000; frame++)
        {
            previous = new DStarFrame(data).getVoiceParameters(previous);

            if(previous.isMaxFrameRepeat())
            {
                return frame;
            }
        }

        return -1;
    }

    @Test
    public void correctedFramesDecodeTheSameAsBytes()
    {
        IAudioCodecV3 codec = new JMBEAudioLibraryV3().getAudioConverterV3("AMBE 3600 x 2400");
        float[] fromBytes = codec.getAudioWithMetadata(encodeTone(32, 200)).getAudio();
        codec = new JMBEAudioLibraryV3().getAudioConverterV3("AMBE 3600 x 2400");
        assertArrayEquals(fromBytes, codec.getAudio(CorrectedDStarFrame.correct(encodeTone(32, 200))), 0.0f);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOtherCorrectedFrames()
    {
        new DStarAudioCodecV3().getAudio(CorrectedAMBEFrame.correct(new byte[9]));
    }

    @Test
    public void tones()
    {
        assertTone(32, 200, Tone.T32);
        assertTone(5, 200, Tone.T5);
        assertTone(122, 200, Tone.T122);
        assertTone(128, 200, Tone.T129_DTMF_1);
        assertTone(131, 200, Tone.T142_DTMF_STAR);
        assertTone(135, 200, Tone.T128_DTMF_0);
        assertTone(143, 200, Tone.T141_DTMF_D);
        assertTone(144, 200, Tone.T160);

        for(int index : new int[]{0, 4, 123, 127, 148, 255})
        {
            assertEquals("Tone index " + index, FrameType.ERASURE, new DStarFrame(encodeTone(index, 200)).getFrameType());
        }

        //Volume 200 is 3.540 - (55 * 0.35495) = -15.98 dB RMS
        IAudioWithMetadata tone = new DStarAudioCodec().getAudioWithMetadata(encodeTone(32, 200));
        assertEquals(Math.pow(10.0, -15.98 / 20.0), rms(tone.getAudio()), 0.007);
        assertEquals("1000.00", tone.getMetadata().get("TONE"));
        IAudioWithMetadata dtmf = new DStarAudioCodec().getAudioWithMetadata(encodeTone(133, 200));
        assertEquals("5", dtmf.getMetadata().get("DTMF"));
    }

    @Test
    public void randomFramesDecodeToFiniteAudio()
    {
        verifyRandomFrames(true);
        verifyRandomFrames(false);
    }

    private static void verifyRandomFrames(boolean chipResponse)
    {
        AMBEChipResponse.setEnabled(chipResponse);
        Random random = new Random(2400);
        DStarAudioCodec codec = new DStarAudioCodec();
        codec.setFeature(DStarAudioCodec.FEATURE_AUTOMATIC_GAIN_CONTROL, false);

        for(int x = 0; x < 5000; x++)
        {
            byte[] data = new byte[9];

            if(x % 2 == 0)
            {
                random.nextBytes(data);
            }
            else
            {
                data = encode(new int[]{random.nextInt(128), random.nextInt(16), random.nextInt(64), random.nextInt(512),
                    random.nextInt(128), random.nextInt(16), random.nextInt(16), random.nextInt(16),
                    random.nextInt(8) << 1});
            }

            for(float sample : codec.getAudio(data))
            {
                assertTrue(Float.isFinite(sample) && Math.abs(sample) <= 1.0f);
            }
        }
    }

    @Test
    public void libraryProvidesCodec()
    {
        assertTrue(new JMBEAudioLibrary().supports("AMBE 3600 x 2400"));
        assertEquals("AMBE 3600 x 2400", new JMBEAudioLibrary().getAudioConverter("AMBE 3600 x 2400").getCodecName());
        assertEquals("AMBE 3600 x 2400", new JMBEAudioLibraryV2().getAudioConverterV2("AMBE 3600 x 2400").getCodecName());
        assertTrue(new JMBEAudioLibraryV3().supports("AMBE 3600 x 2400"));
        assertEquals("AMBE 3600 x 2400", new JMBEAudioLibraryV3().getAudioConverterV3("AMBE 3600 x 2400").getCodecName());
        assertEquals("AMBE 3600 x 2450", new JMBEAudioLibrary().getAudioConverter("AMBE 3600 x 2450").getCodecName());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsWrongFrameLength()
    {
        new DStarFrame(new byte[12]);
    }

    private static void assertTone(int index, int volume, Tone expected)
    {
        DStarFrame frame = new DStarFrame(encodeTone(index, volume));
        assertTrue(frame.isToneFrame());
        assertEquals(expected, frame.getToneParameters().getTone());
    }

    private static double steps(int value)
    {
        return DStarFundamentalFrequency.fromValue(value).getFrequency() / (2.0 * Math.PI) * (1 << 19);
    }

    private static double rms(float[] samples)
    {
        double sum = 0;

        for(float sample : samples)
        {
            sum += sample * sample;
        }

        return Math.sqrt(sum / samples.length);
    }

    private static void flip(byte[] data, int[] vector, int index)
    {
        data[vector[index] / 8] ^= (byte)(1 << (vector[index] % 8));
    }

    private static void set(BinaryFrame bits, int[] indices, int value)
    {
        for(int x = 0; x < indices.length; x++)
        {
            if(((value >> (indices.length - 1 - x)) & 1) == 1)
            {
                bits.set(indices[x]);
            }
        }
    }

    private static byte[] encode(int[] b)
    {
        BinaryFrame bits = new BinaryFrame(49);

        for(int x = 0; x < b.length; x++)
        {
            set(bits, DStarFrame.PARAMETERS[x], x == 8 ? b[x] >> 1 : b[x]);
        }

        return encode(bits);
    }

    private static byte[] encodeTone(int index, int volume)
    {
        int selector = 0;

        while(DStarFrame.TONE_INDEX_HIGH[selector] != index >> 5)
        {
            selector++;
        }

        BinaryFrame bits = new BinaryFrame(49);
        set(bits, DStarFrame.PARAMETERS[0], 126);
        set(bits, DStarFrame.TONE_SELECTOR, selector);
        set(bits, DStarFrame.TONE_INDEX_LOW, index & 0x1F);
        set(bits, DStarFrame.TONE_VOLUME, volume);
        return encode(bits);
    }

    /**
     * Adds forward error correction, scrambles C1 and interleaves the information bits.
     */
    private static byte[] encode(BinaryFrame bits)
    {
        BinaryFrame c0 = golay(bits, 0, 24);
        BinaryFrame c1 = golay(bits, 12, 23);

        if(c0.cardinality() % 2 == 1)
        {
            c0.set(23);
        }

        int scrambler = 16 * bits.getInt(0, 11);

        for(int x = 0; x < 23; x++)
        {
            scrambler = (173 * scrambler + 13849) % 65536;

            if(scrambler >= 32768)
            {
                c1.flip(x);
            }
        }

        byte[] data = new byte[9];
        write(data, VECTOR_C0, c0, 0);
        write(data, VECTOR_C1, c1, 0);
        write(data, VECTOR_C2, bits, 24);
        write(data, VECTOR_C3, bits, 35);
        return data;
    }

    private static BinaryFrame golay(BinaryFrame bits, int offset, int length)
    {
        BinaryFrame vector = new BinaryFrame(length);
        int checksum = 0;

        for(int x = 0; x < 12; x++)
        {
            if(bits.get(offset + x))
            {
                vector.set(x);
                checksum ^= Golay23.CHECKSUMS[x];
            }
        }

        vector.load(12, 11, checksum);
        return vector;
    }

    private static void write(byte[] data, int[] vector, BinaryFrame bits, int offset)
    {
        for(int x = 0; x < vector.length; x++)
        {
            if(bits.get(offset + x))
            {
                flip(data, vector, x);
            }
        }
    }
}
