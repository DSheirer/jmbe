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

package jmbe.frame;

/**
 * One clear, channel decoded TETRAPOL speech segment (PAS 0001-2 section 6.1).
 * The host removes the discriminator, associated signalling bits X and Y, CRC and channel coding.
 */
public final class CorrectedTetrapolFrame implements ICorrectedFrame
{
    public static final int FRAME_BITS = 120;
    public static final int FRAME_LENGTH_BYTES = FRAME_BITS / 8;

    private final int[] mBits;
    private final boolean mBadFrame;

    private CorrectedTetrapolFrame(int[] bits, boolean badFrame)
    {
        mBits = bits;
        mBadFrame = badFrame;
    }

    /**
     * @param frame v0 through v119 packed MSB first, 15 bytes
     * @param badFrame true for a failed CRC or an erased frame
     */
    public static CorrectedTetrapolFrame fromSpeechBits(byte[] frame, boolean badFrame)
    {
        if(frame == null || frame.length != FRAME_LENGTH_BYTES)
        {
            throw new IllegalArgumentException("Expected 15 bytes of TETRAPOL speech");
        }

        return new CorrectedTetrapolFrame(CorrectedACELPFrame.unpack(frame, FRAME_BITS), badFrame);
    }

    /** @return a copy of the speech bits in transmission order, one bit per element */
    public int[] getSpeechBits()
    {
        return mBits.clone();
    }

    public boolean isBadFrame()
    {
        return mBadFrame;
    }

    /** The host supplies speech bits without a count of corrected channel errors. */
    @Override
    public int[] getErrors()
    {
        return new int[]{0};
    }

    @Override
    public int getErrorCountTotal()
    {
        return 0;
    }
}
