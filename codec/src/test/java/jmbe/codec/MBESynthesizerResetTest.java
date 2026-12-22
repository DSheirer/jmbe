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


package jmbe.codec;

import java.util.Arrays;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

/**
 * Tests that resetting the synthesizer phase aligns the voiced harmonics and discards the phases of the previous call.
 */
public class MBESynthesizerResetTest
{
    private static final int HARMONICS = 20;
    //Fundamental with a pitch period of exactly 50 samples
    private static final float FUNDAMENTAL = (float)(2.0 * Math.PI / 50.0);

    /**
     * Harmonics that start phase aligned stay aligned while the pitch is constant.  They peak together once per pitch
     * period, where the voiced audio is the sum of twice the amplitude of each harmonic (Alg #127).
     */
    @Test
    public void harmonicsArePhaseAligned()
    {
        TestSynthesizer synthesizer = new TestSynthesizer();
        float[] audio = null;

        for(int frame = 0; frame < 10; frame++)
        {
            audio = synthesizer.synthesize(FUNDAMENTAL);
        }

        //Only check the last frame, since the first frame also depends on the state of the frame before it
        float peak = 0.0f;

        for(float sample : audio)
        {
            peak = Math.max(peak, sample);
        }

        assertEquals(2.0f * HARMONICS, peak, 0.05f);
    }

    /**
     * Audio after a reset is the same as the audio from a new synthesizer.
     */
    @Test
    public void resetDiscardsPreviousCall()
    {
        TestSynthesizer used = new TestSynthesizer();

        for(int frame = 0; frame < 5; frame++)
        {
            used.synthesize(FUNDAMENTAL * (1.0f + (0.03f * frame)));
        }

        used.reset();
        TestSynthesizer unused = new TestSynthesizer();

        for(int frame = 0; frame < 3; frame++)
        {
            assertArrayEquals(unused.synthesize(FUNDAMENTAL), used.synthesize(FUNDAMENTAL), 0.0f);
        }
    }

    /**
     * Synthesizes fully voiced frames with equal harmonic amplitudes.  Alg #140 adds no random phase to these frames.
     */
    private static class TestSynthesizer extends MBESynthesizer
    {
        private MBEModelParameters mPreviousFrame;

        private TestSynthesizer()
        {
            reset();
        }

        @Override
        public void reset()
        {
            super.reset();
            mPreviousFrame = createFrame(FUNDAMENTAL);
        }

        @Override
        protected MBEModelParameters getPreviousFrame()
        {
            return mPreviousFrame;
        }

        private float[] synthesize(float fundamental)
        {
            MBEModelParameters frame = createFrame(fundamental);
            float[] audio = getVoiced(frame);
            mPreviousFrame = frame;
            return audio;
        }

        private static MBEModelParameters createFrame(float fundamental)
        {
            MBEModelParameters frame = new MBEModelParameters(new IFundamentalFrequency()
            {
                @Override
                public String getName()
                {
                    return "TEST";
                }

                @Override
                public FrameType getFrameType()
                {
                    return FrameType.VOICE;
                }

                @Override
                public float getFrequency()
                {
                    return fundamental;
                }

                @Override
                public int getL()
                {
                    return HARMONICS;
                }
            }){};

            //Index 0 is unused
            boolean[] voicing = new boolean[HARMONICS + 1];
            Arrays.fill(voicing, 1, voicing.length, true);
            frame.setVoicingDecisions(voicing);

            float[] amplitudes = new float[HARMONICS + 1];
            Arrays.fill(amplitudes, 1, amplitudes.length, 1.0f);
            frame.setEnhancedSpectralAmplitudes(amplitudes);

            return frame;
        }
    }
}
