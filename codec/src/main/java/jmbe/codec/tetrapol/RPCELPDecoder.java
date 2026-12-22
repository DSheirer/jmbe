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

/** Stateful floating point implementation of PAS 0001-7 v1.0.3 sections 5 and 6. */
final class RPCELPDecoder
{
    static final int FRAME_SAMPLES = 160;
    private static final int HISTORY = 104;
    private static final int[] LENGTH = {56, 48, 56};
    private static final double[] WEIGHT = {0.125, 0.5, 0.875};

    //Estimated bit ranking, MSB to LSB within each field. See docs/TETRAPOL.md.
    private static final int[][] LAR = {
        {1, 0, 23, 22, 21}, {2, 27, 26, 25, 24}, {3, 30, 29, 28}, {4, 31, 33, 32}, {5, 36, 35, 34},
        {39, 38, 37}, {42, 41, 40}, {45, 44, 43}, {47, 46, 48}, {51, 50, 49}
    };
    private static final int[][] LAG = {
        {6, 58, 57, 56, 55, 54, 53, 52}, {11, 79, 78, 77, 76, 75, 81, 80}, {16, 103, 102, 101, 100, 99, 98, 97}
    };
    private static final int[][] PITCH_GAIN = {{7, 60, 59}, {12, 83, 82}, {17, 105, 104}};
    private static final int[][] PULSE_GAIN = {{8, 63, 62, 61, 64}, {13, 87, 86, 85, 84}, {18, 109, 108, 107, 106}};
    private static final int[][] DECIMATION = {{10, 9}, {15, 14}, {20, 19}};
    private static final int[][] CODEWORD = {
        {74, 73, 72, 71, 70, 69, 68, 67, 66, 65}, {95, 94, 93, 92, 91, 90, 89, 88, 96},
        {111, 110, 119, 118, 117, 116, 115, 114, 113, 112}
    };

    //Tables 5, 6 and 8. The two fractional delay filters are time reversals of each other.
    private static final int[] H1 = {521, -677, 968, -1694, 6775, 3387, -1355, 847, -616, 484};
    private static final double[] QLB = {0.30, 0.45, 0.60, 0.74, 0.86, 0.98, 1.14, 1.23};
    private static final int[] QLBG = {0, 5, 11, 19, 27, 35, 43, 51, 59, 71, 87, 103, 119, 143, 175, 207,
        239, 287, 351, 415, 479, 575, 703, 831, 959, 1151, 1407, 1663, 1919, 2303, 2815, 3583};

    private final double[] mPrevious = new double[10];
    private final double[] mCurrent = new double[10];
    private final double[] mReflection = new double[10];
    private final double[] mLattice = new double[11];
    private final double[] mResidual = new double[HISTORY + 56];

    void reset()
    {
        Arrays.fill(mPrevious, 0);
        Arrays.fill(mLattice, 0);
        Arrays.fill(mResidual, 0);
    }

    private static int read(int[] bits, int[] positions)
    {
        int value = 0;
        for(int position: positions)
        {
            value = (value << 1) | bits[position];
        }
        return value;
    }

    float[] decode(int[] bits)
    {
        for(int i = 0; i < LAR.length; i++)
        {
            mCurrent[i] = EstimatedLAR.lookup(i, read(bits, LAR[i]));
        }

        float[] audio = new float[FRAME_SAMPLES];
        int offset = 0;
        for(int s = 0; s < LENGTH.length; s++)
        {
            for(int i = 0; i < LAR.length; i++)
            {
                mReflection[i] = reflection(mPrevious[i] + WEIGHT[s] * (mCurrent[i] - mPrevious[i]));
            }

            int length = LENGTH[s];
            Arrays.fill(mResidual, HISTORY, HISTORY + length, 0);
            addPulses(mResidual, HISTORY, length, read(bits, DECIMATION[s]), read(bits, CODEWORD[s]),
                QLBG[read(bits, PULSE_GAIN[s])]);
            int lag = read(bits, LAG[s]);
            double gain = lag == 255 ? 0 : QLB[read(bits, PITCH_GAIN[s])];
            //Strongly resonant frames can sustain runaway pitch feedback with the estimated LARs.
            //Limit the gain to the highest sub-unity level in Table 6 in this region.
            if(mReflection[1] > 0.95)
            {
                gain = Math.min(gain, 0.98);
            }

            int delay = 20 + lag / 3;
            for(int k = 0; k < length; k++)
            {
                //Repeat the selected past vector for lags shorter than the subframe (equation 29).
                double pitch = gain == 0 ? 0 : gain * predict(mResidual, HISTORY - delay + k % delay, lag % 3);
                double residual = saturate(mResidual[HISTORY + k] + pitch);
                mResidual[HISTORY + k] = residual;
                audio[offset++] = synthesize(residual);
            }
            System.arraycopy(mResidual, length, mResidual, 0, HISTORY);
        }

        System.arraycopy(mCurrent, 0, mPrevious, 0, mCurrent.length);
        return audio;
    }

    //Equation 21, inverse of the segmented approximation to log area ratio.
    static double reflection(double lar)
    {
        double value = Math.abs(lar);
        if(value < 0.675)
        {
            return lar;
        }
        return Math.copySign(value < 1.225 ? 0.5 * value + 0.3375 : 0.125 * value + 0.796875, lar);
    }

    //Equation 33. Zero extend outside the previous 104 samples, including at the current subframe.
    static double predict(double[] history, int index, int fraction)
    {
        if(fraction == 0)
        {
            return history[index];
        }

        double sum = 0;
        for(int i = 0; i < H1.length; i++)
        {
            int sample = index + 4 - i;
            if(sample >= 0 && sample < HISTORY)
            {
                sum += history[sample] * H1[fraction == 1 ? i : 9 - i];
            }
        }
        return sum / 8192;
    }

    /**
     * Reconstruct signed regularly spaced pulses (sections 5.18 and 6.1). The packing for partial
     * grids is inferred from tone frames. Enumerate phases in order, with one sign bit per pulse
     * that fits. Early phases can fit one more pulse, hence twice as many sign combinations.
     */
    static void addPulses(double[] output, int offset, int length, int decimation, int word, int gain)
    {
        int spacing = switch(decimation)
        {
            case 0 -> 8;
            case 1 -> 12;
            case 2 -> 15;
            default -> length;
        };
        int count = length / spacing;
        int extra = length % spacing;
        int split = extra << (count + 1);
        int padding = length == 56 ? decimation : Math.max(0, decimation - 1);
        int code = word >> padding;
        int phase;
        if(code < split)
        {
            count++;
            phase = code >> count;
        }
        else
        {
            code -= split;
            phase = extra + (code >> count);
        }

        //Unused codes can result from errors in the unprotected bits. Retain only the pitch contribution.
        if(phase >= spacing)
        {
            return;
        }

        for(int i = 0; i < count; i++)
        {
            int mask = 1 << (count - 1 - i);
            output[offset + phase + i * spacing] = (code & mask) == 0 ? -gain : gain;
        }
    }

    //Inverse of the analysis lattice (equation 23). The backward state update uses addition.
    private float synthesize(double sample)
    {
        for(int i = mReflection.length - 1; i >= 0; i--)
        {
            sample -= mReflection[i] * mLattice[i];
            mLattice[i + 1] = saturate(mLattice[i] + mReflection[i] * sample);
        }
        mLattice[0] = saturate(sample);
        return (float)(Math.max(-4096, Math.min(4095, Math.rint(sample))) / 4096);
    }

    //Bound feedback on damaged frames, particularly when a pitch gain above unity persists.
    private static double saturate(double sample)
    {
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample));
    }
}
