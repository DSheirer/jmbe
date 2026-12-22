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
import jmbe.codec.ambe.ambePlus.DifferentialGain;
import jmbe.codec.ambe.ambePlus.HOCB5;
import jmbe.codec.ambe.ambePlus.HOCB6;
import jmbe.codec.ambe.ambePlus.HOCB7;
import jmbe.codec.ambe.ambePlus.HOCB8;
import jmbe.codec.ambe.ambePlus.LMPRBlockLength;
import jmbe.codec.ambe.ambePlus.PRBA24;
import jmbe.codec.ambe.ambePlus.PRBA58;
import jmbe.codec.ambe.ambePlus.VoicingDecision;

/**
 * D-STAR (AMBE 3600 x 2400) voice model parameters.
 *
 * The spectral amplitude reconstruction is shared with AMBE+2 and uses the AMBE+ quantizer tables.  There is no
 * published specification for the D-STAR vocoder.  Where this class departs from AMBE+2 (gain, prediction coefficient, 20
 * harmonic block lengths and invalid frame handling) the values are from the mbelib-neo project's measurements of the
 * DVSI AMBE-3000: https://github.com/arancormonk/mbelib-neo/blob/main/docs/dvsi-parity.md
 */
public class DStarModelParameters extends AMBEModelParameters
{
    private static final float RHO = 0.8f;
    private static final float GAIN_SCALE = 2.0f;
    private static final float GAIN_OFFSET = -0.09f;
    private static final float ODD_GAIN_STEP = 0.068f;
    private static final int[] BLOCK_LENGTHS_L20 = {0, 4, 5, 5, 6};
    //Measured mute threshold: 342 errors' worth of the 0.99 average, over the 47 Golay coded bits.
    private static final float MUTE_ERROR_RATE = 3.42f / 47.0f;

    /**
     * Creates a default set of model parameters to be used as an initial frame
     */
    public DStarModelParameters()
    {
        super(DStarFundamentalFrequency.SILENCE);
        setDefaults(FrameType.VOICE);
    }

    /**
     * Constructs model parameters for a non-tone frame
     */
    public DStarModelParameters(IFundamentalFrequency fundamental, int[] b, int[] errors, AMBEModelParameters previous)
    {
        super(fundamental, b, errors, previous);
    }

    /**
     * D-STAR silence frames are decoded as unvoiced speech, not as AMBE+2 comfort noise.
     */
    @Override
    protected boolean isComfortNoiseFrame(IFundamentalFrequency fundamental, int[] b, int[] errors)
    {
        return false;
    }

    /**
     * Unlike AMBE+2, a silence frame is valid.
     */
    @Override
    protected boolean isInvalidFrame(IFundamentalFrequency fundamental, int[] errors)
    {
        return errors[0] >= 4 || fundamental.getFrameType() == FrameType.ERASURE || getChipErrorRate() > MUTE_ERROR_RATE;
    }

    @Override
    protected float getMuteErrorRate()
    {
        return MUTE_ERROR_RATE;
    }

    /**
     * An invalid frame repeats the previous frame, with the chip response either on or off.
     */
    @Override
    protected boolean isErasureRepeated()
    {
        return true;
    }

    /**
     * A repeated D-STAR frame leaves the previous frame's amplitudes as the prediction memory.
     */
    @Override
    protected AMBEModelParameters decodeMemory(IFundamentalFrequency fundamental, int[] b, AMBEModelParameters previous)
    {
        return null;
    }

    @Override
    protected boolean isBandVoiced(int b1, int band)
    {
        return VoicingDecision.fromValue(b1).isVoiced(band);
    }

    /**
     * D-STAR gain is absolute, with no contribution from the previous frame.  The odd entries of the published AMBE+
     * table are interpolations, so they're replaced by the measured step above the preceding even entry.
     */
    @Override
    protected float decodeGain(int b2, float previousGain)
    {
        boolean odd = (b2 & 1) == 1;
        float level = DifferentialGain.fromValue(odd ? b2 - 1 : b2).getGain() + (odd ? ODD_GAIN_STEP : 0.0f);
        return (GAIN_SCALE * level) + GAIN_OFFSET;
    }

    @Override
    protected float[] getPRBA24(int b3)
    {
        PRBA24 prba = PRBA24.fromValue(b3);
        return new float[]{prba.getG2(), prba.getG3(), prba.getG4()};
    }

    @Override
    protected float[] getPRBA58(int b4)
    {
        PRBA58 prba = PRBA58.fromValue(b4);
        return new float[]{prba.getG5(), prba.getG6(), prba.getG7(), prba.getG8()};
    }

    @Override
    protected float[] getHigherOrderCoefficients(int block, int index)
    {
        return switch(block)
        {
            case 1 -> HOCB5.fromValue(index).getCoefficients();
            case 2 -> HOCB6.fromValue(index).getCoefficients();
            case 3 -> HOCB7.fromValue(index).getCoefficients();
            case 4 -> HOCB8.fromValue(index).getCoefficients();
            default -> throw new IllegalArgumentException("Block must be in range 1-4.  Unsupported value: " + block);
        };
    }

    @Override
    protected int[] getBlockLengths()
    {
        return getL() == 20 ? BLOCK_LENGTHS_L20 : LMPRBlockLength.fromValue(getL()).getBlockLengths();
    }

    @Override
    protected float getPredictionCoefficient()
    {
        return RHO;
    }
}
