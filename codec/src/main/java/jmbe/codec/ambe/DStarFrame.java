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

import java.util.Arrays;
import jmbe.binary.BinaryFrame;
import jmbe.codec.FrameType;
import jmbe.codec.ambe.tone.Tone;
import jmbe.codec.ambe.tone.ToneGenerator;
import jmbe.codec.ambe.tone.ToneParameters;
import jmbe.frame.CorrectedDStarFrame;

/**
 * D-STAR AMBE 3600 (2400 bps data and 1200 bps FEC) frame decoder
 *
 * See {@link CorrectedDStarFrame} for the frame byte layout.
 */
public class DStarFrame implements IAMBEFrame
{
    //Parameter bit indices into the 49 information bits: C0 (0-11), C1 (12-23), C2 (24-34), C3 (35-48).
    static final int[][] PARAMETERS = {
        {0, 1, 2, 3, 4, 5, 48},              //b0 fundamental frequency
        {38, 39, 40, 41},                    //b1 voicing
        {6, 7, 8, 9, 42, 43},                //b2 gain
        {10, 11, 12, 13, 14, 15, 16, 44, 45},//b3 PRBA 2-4
        {17, 18, 19, 20, 21, 46, 47},        //b4 PRBA 5-8
        {22, 23, 25, 26},                    //b5 HOC 1
        {27, 28, 29, 30},                    //b6 HOC 2
        {31, 32, 33, 34},                    //b7 HOC 3
        {35, 36, 37}};                       //b8 HOC 4 (3 most significant bits, least significant bit is always 0)

    static final int[] TONE_SELECTOR = {6, 7, 8};
    static final int[] TONE_INDEX_LOW = {9, 42, 43, 10, 11};
    static final int[] TONE_VOLUME = {12, 13, 14, 15, 16, 44, 45, 17};
    //Three most significant bits of the tone index for each selector value
    static final int[] TONE_INDEX_HIGH = {4, 0, 1, 2, 3, 7, 6, 5};

    private static final int FIRST_DTMF_INDEX = 128;
    private static final int FIRST_CALL_PROGRESS_INDEX = 144;
    private static final int LAST_TONE_INDEX = 147;
    private static final int LAST_DISCRETE_TONE_INDEX = 122;
    //D-STAR orders DTMF by keypad column, then row
    private static final Tone[] DTMF_TONES = {Tone.T129_DTMF_1, Tone.T132_DTMF_4, Tone.T135_DTMF_7, Tone.T142_DTMF_STAR,
        Tone.T130_DTMF_2, Tone.T133_DTMF_5, Tone.T136_DTMF_8, Tone.T128_DTMF_0, Tone.T131_DTMF_3, Tone.T134_DTMF_6,
        Tone.T137_DTMF_9, Tone.T143_DTMF_POUND, Tone.T138_DTMF_A, Tone.T139_DTMF_B, Tone.T140_DTMF_C, Tone.T141_DTMF_D};
    private static final Tone[] CALL_PROGRESS_TONES = {Tone.T160, Tone.T161, Tone.T162, Tone.T163};

    //RMS level of each tone component, relative to full scale, measured from the DVSI AMBE-3000 by mbelib-neo
    private static final double TONE_MAXIMUM_LEVEL_DB = 3.540;
    private static final double TONE_LEVEL_DB_PER_STEP = 0.35495;
    private static final double PEAK_TO_RMS_DB = 20.0 * Math.log10(Math.sqrt(2.0));
    private static final int MAXIMUM_AMPLITUDE = 127;

    private final int[] mErrors;
    private final int[] mB = new int[PARAMETERS.length];
    private DStarFundamentalFrequency mFundamentalFrequency;
    private ToneParameters mToneParameters;

    /**
     * Constructs a D-STAR voice or tone frame
     *
     * @param frame byte array containing the 9 bytes (72 bits) of frame data
     */
    public DStarFrame(byte[] frame)
    {
        this(CorrectedDStarFrame.correct(frame));
    }

    /**
     * Constructs a D-STAR voice or tone frame from a frame that has already been error corrected.
     *
     * @param correctedFrame with error corrected vectors c0 and c1
     */
    public DStarFrame(CorrectedDStarFrame correctedFrame)
    {
        mErrors = correctedFrame.getErrors();
        decode(correctedFrame);
    }

    private void decode(CorrectedDStarFrame correctedFrame)
    {
        BinaryFrame bits = new BinaryFrame(49);
        bits.load(0, 12, correctedFrame.getC0().getInt(0, 11));
        bits.load(12, 12, correctedFrame.getC1().getInt(0, 11));
        bits.load(24, 11, correctedFrame.getC2().getInt(0, 10));
        bits.load(35, 14, correctedFrame.getC3().getInt(0, 13));

        for(int x = 0; x < PARAMETERS.length; x++)
        {
            mB[x] = bits.getInt(PARAMETERS[x]);
        }

        mB[8] <<= 1;
        mFundamentalFrequency = DStarFundamentalFrequency.fromValue(mB[0]);

        if(mFundamentalFrequency.getFrameType() == FrameType.TONE)
        {
            Tone tone = getTone((TONE_INDEX_HIGH[bits.getInt(TONE_SELECTOR)] << 5) + bits.getInt(TONE_INDEX_LOW));

            if(tone == Tone.INVALID || mErrors[0] >= 4 || (mErrors[0] + mErrors[1]) >= 6)
            {
                //Same handling as an erasure: repeat the previous frame.
                mFundamentalFrequency = DStarFundamentalFrequency.fromValue(127);
            }
            else
            {
                mToneParameters = new ToneParameters(tone, getAmplitude(bits.getInt(TONE_VOLUME)));
            }
        }
    }

    /**
     * Converts the D-STAR tone index to a tone.
     */
    private static Tone getTone(int index)
    {
        if(index <= LAST_DISCRETE_TONE_INDEX)
        {
            return Tone.fromValue(index);
        }

        if(FIRST_DTMF_INDEX <= index && index < FIRST_CALL_PROGRESS_INDEX)
        {
            return DTMF_TONES[index - FIRST_DTMF_INDEX];
        }

        if(FIRST_CALL_PROGRESS_INDEX <= index && index <= LAST_TONE_INDEX)
        {
            return CALL_PROGRESS_TONES[index - FIRST_CALL_PROGRESS_INDEX];
        }

        return Tone.INVALID;
    }

    /**
     * Converts the D-STAR tone volume to the nearest equivalent AMBE+2 tone amplitude used by the tone generator.  One
     * amplitude step is about two volume steps (0.7 dB).
     */
    private static int getAmplitude(int volume)
    {
        double peak = TONE_MAXIMUM_LEVEL_DB + (TONE_LEVEL_DB_PER_STEP * (volume - 255)) + PEAK_TO_RMS_DB;
        long amplitude = Math.round(64 + ((peak - ToneGenerator.TONE_DB_AT_AD_64) / ToneGenerator.TONE_DB_PER_AD));
        return (int)Math.max(0, Math.min(MAXIMUM_AMPLITUDE, amplitude));
    }

    /**
     * Quantized parameter values b0 - b8
     */
    public int[] getB()
    {
        return mB;
    }

    /**
     * Fundamental frequency for this frame
     */
    public DStarFundamentalFrequency getFundamentalFrequency()
    {
        return mFundamentalFrequency;
    }

    /**
     * Error counts for the C0 and C1 vectors
     */
    public int[] getErrors()
    {
        return mErrors;
    }

    @Override
    public FrameType getFrameType()
    {
        return mFundamentalFrequency.getFrameType();
    }

    @Override
    public boolean isToneFrame()
    {
        return getFrameType() == FrameType.TONE;
    }

    @Override
    public AMBEModelParameters getVoiceParameters(AMBEModelParameters previous)
    {
        if(isToneFrame())
        {
            return new DStarModelParameters();
        }

        return new DStarModelParameters(mFundamentalFrequency, mB, mErrors, previous);
    }

    @Override
    public ToneParameters getToneParameters()
    {
        if(isToneFrame())
        {
            return mToneParameters;
        }

        throw new IllegalStateException("Frame type [" + getFrameType() + "] does not provide tone model parameters");
    }

    @Override
    public String toString()
    {
        StringBuilder sb = new StringBuilder();
        sb.append(getFrameType()).append(" FRAME ");

        if(isToneFrame())
        {
            sb.append(" TONE:").append(mToneParameters.getTone());
            sb.append(" AMPLITUDE:").append(mToneParameters.getAmplitude());
        }
        else
        {
            sb.append(" FUND:").append(mFundamentalFrequency);
        }

        sb.append(" ERRORS:").append(Arrays.toString(mErrors));
        return sb.toString();
    }
}
