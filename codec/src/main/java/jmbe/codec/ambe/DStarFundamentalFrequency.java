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

import jmbe.codec.FrameType;
import jmbe.codec.IFundamentalFrequency;

/**
 * D-STAR (AMBE 3600 x 2400) fundamental frequency, harmonic count and frame type for each b0 value.
 *
 * D-STAR does not use the AMBE+2 (TIA-102.BABA) pitch table.  Values 0-123 are all voice, where AMBE+2 uses 120-123 as
 * erasures, and the pitch follows a different logarithmic law.  The law's constants, the harmonic count and the meaning
 * of values 124-127 are from the mbelib-neo project's measurements of the DVSI AMBE-3000:
 * https://github.com/arancormonk/mbelib-neo/blob/main/docs/dvsi-parity.md
 */
public final class DStarFundamentalFrequency implements IFundamentalFrequency
{
    private static final int SILENCE_VALUE = 124;
    private static final int TONE_VALUE = 126;
    private static final double LOG2_OFFSET = -4.24738;
    private static final double LOG2_SLOPE = 0.0217705;
    private static final double SILENCE_FREQUENCY = 1.0 / 32.0;
    private static final int SILENCE_HARMONICS = 14;
    private static final int MINIMUM_HARMONICS = 9;
    private static final int MAXIMUM_HARMONICS = 56;
    private static final DStarFundamentalFrequency[] VALUES = new DStarFundamentalFrequency[128];

    static
    {
        for(int value = 0; value < VALUES.length; value++)
        {
            VALUES[value] = new DStarFundamentalFrequency(value);
        }
    }

    /**
     * Silence entry, also used as the default at the start of a call.
     */
    public static final DStarFundamentalFrequency SILENCE = VALUES[SILENCE_VALUE];

    private final int mValue;
    private final float mFrequency;
    private final int mL;
    private final FrameType mFrameType;

    private DStarFundamentalFrequency(int value)
    {
        mValue = value;

        if(value < SILENCE_VALUE)
        {
            double frequency = Math.pow(2.0, LOG2_OFFSET - (LOG2_SLOPE * (value + 0.5)));
            mFrequency = (float)(frequency * 2.0 * Math.PI);
            //Harmonics at or below 92.54% of the 4 kHz Nyquist frequency
            mL = Math.max(MINIMUM_HARMONICS, Math.min(MAXIMUM_HARMONICS, (int)(0.9254 * 0.5 / frequency)));
            mFrameType = FrameType.VOICE;
        }
        else
        {
            mFrequency = (float)(SILENCE_FREQUENCY * 2.0 * Math.PI);
            mL = SILENCE_HARMONICS;
            mFrameType = switch(value)
            {
                case SILENCE_VALUE -> FrameType.SILENCE;
                case TONE_VALUE -> FrameType.TONE;
                default -> FrameType.ERASURE; //125 and 127
            };
        }
    }

    /**
     * Lookup the entry for the b0 value
     * @param value in range 0-127
     */
    public static DStarFundamentalFrequency fromValue(int value)
    {
        if(0 <= value && value < VALUES.length)
        {
            return VALUES[value];
        }

        throw new IllegalArgumentException("Fundamental frequency value must be in the range 0 - 127.  Unrecognized: " + value);
    }

    @Override
    public String getName()
    {
        return "W" + mValue;
    }

    /**
     * Fundamental frequency in radians per sample
     */
    @Override
    public float getFrequency()
    {
        return mFrequency;
    }

    @Override
    public int getL()
    {
        return mL;
    }

    @Override
    public FrameType getFrameType()
    {
        return mFrameType;
    }

    @Override
    public String toString()
    {
        return getName();
    }
}
