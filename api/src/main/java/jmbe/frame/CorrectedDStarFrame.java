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

package jmbe.frame;

import java.nio.ByteOrder;
import java.util.Arrays;
import jmbe.binary.BinaryFrame;
import jmbe.edac.Golay23;
import jmbe.edac.Golay24;

/**
 * D-STAR AMBE 3600 (2400 bps data and 1200 bps FEC) voice frame split into vectors c0 through c3, with c0 error checked
 * and corrected, and c1 descrambled, error checked and corrected.  Vectors c2 and c3 are not error protected.
 *
 * Frame data is the 9 voice bytes of a D-STAR DV frame, without the 3 slow data bytes, in the byte layout used by D-STAR
 * gateways, reflectors and the DVSI AMBE-3000: the first bit on the air is the least significant bit of the first byte.
 */
public class CorrectedDStarFrame implements ICorrectedFrame
{
    /**
     * Length of a D-STAR voice frame in bytes (72 bits).
     */
    public static final int FRAME_LENGTH_BYTES = 9;

    //Over-the-air bit index for each vector bit, most significant bit first
    private static final int[] VECTOR_C0 = {7, 1, 11, 21, 31, 25, 35, 45, 55, 49, 59, 69, 6, 0, 10, 20, 30, 24, 34, 44,
        54, 48, 58, 68};
    private static final int[] VECTOR_C1 = {5, 15, 9, 19, 29, 39, 33, 43, 53, 63, 57, 67, 4, 14, 8, 18, 28, 38, 32, 42,
        52, 62, 56};
    private static final int[] VECTOR_C2 = {66, 3, 13, 23, 17, 27, 37, 47, 41, 51, 61};
    private static final int[] VECTOR_C3 = {71, 65, 2, 12, 22, 16, 26, 36, 46, 40, 50, 60, 70, 64};

    private final BinaryFrame mC0;
    private final BinaryFrame mC1;
    private final BinaryFrame mC2;
    private final BinaryFrame mC3;
    private final int[] mErrors = new int[2];

    private CorrectedDStarFrame(BinaryFrame frame)
    {
        mC0 = getVector(frame, VECTOR_C0);
        mC1 = getVector(frame, VECTOR_C1);
        mC2 = getVector(frame, VECTOR_C2);
        mC3 = getVector(frame, VECTOR_C3);

        //Error check C0, then descramble and error check C1
        mErrors[0] = Golay24.checkAndCorrect(mC0, 0);
        MBEScrambler.descramble(mC1, mC0.getInt(0, 11), 0, 23);
        mErrors[1] = Golay23.checkAndCorrect(mC1, 0);
    }

    /**
     * Splits the 9-byte D-STAR voice frame into vectors c0 through c3, error checks and corrects c0, then descrambles,
     * error checks and corrects c1.
     *
     * @param data 9-byte (72-bit) D-STAR voice frame
     * @return corrected frame
     */
    public static CorrectedDStarFrame correct(byte[] data)
    {
        if(data.length != FRAME_LENGTH_BYTES)
        {
            throw new IllegalArgumentException("D-STAR voice frame must be " + FRAME_LENGTH_BYTES + " bytes.  Length: " +
                data.length);
        }

        //BIG_ENDIAN loads the least significant bit of each byte first
        return new CorrectedDStarFrame(BinaryFrame.fromBytes(data, ByteOrder.BIG_ENDIAN));
    }

    private static BinaryFrame getVector(BinaryFrame frame, int[] indexes)
    {
        BinaryFrame vector = new BinaryFrame(indexes.length);

        for(int x = 0; x < indexes.length; x++)
        {
            if(frame.get(indexes[x]))
            {
                vector.set(x);
            }
        }

        return vector;
    }

    /**
     * Golay(24,12) protected vector c0 (24 bits) after error correction.
     */
    public BinaryFrame getC0()
    {
        return mC0;
    }

    /**
     * Golay(23,12) protected vector c1 (23 bits) after descrambling and error correction.
     */
    public BinaryFrame getC1()
    {
        return mC1;
    }

    /**
     * Unprotected vector c2 (11 bits).
     */
    public BinaryFrame getC2()
    {
        return mC2;
    }

    /**
     * Unprotected vector c3 (14 bits).
     */
    public BinaryFrame getC3()
    {
        return mC3;
    }

    /**
     * Error counts for vectors c0 and c1.
     */
    @Override
    public int[] getErrors()
    {
        return mErrors;
    }

    /**
     * Sum of the error counts for vectors c0 and c1.
     */
    @Override
    public int getErrorCountTotal()
    {
        return mErrors[0] + mErrors[1];
    }

    @Override
    public String toString()
    {
        return "D-STAR ERRORS:" + Arrays.toString(mErrors);
    }
}
