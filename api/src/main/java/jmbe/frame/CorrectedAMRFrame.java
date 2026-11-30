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

import jmbe.edac.TetraSpeechChannelDecoder;

/**
 * AMR 4.75 kbps 20 ms speech frame of 95 bits after channel decoding, with its bad frame indicator.  The speech bits
 * are in the 3GPP TS 26.073 parameter order (the order of the AMR reference codec and the TETRA channel coding), not
 * the TS 26.101 sensitivity order used by AMR storage formats.
 *
 * A TETRA speech traffic channel (TCH/S) time slot carries three AMR frames in 432 type-4 bits (the descrambled
 * type-5 bits of blocks 1 and 2).  Use correct() to channel decode a time slot, or correctStolen() to channel decode
 * the second half slot (block 2) when the first half slot was stolen for signalling.  Use fromSpeechBits() for a
 * frame that was channel decoded by the host application.
 */
public class CorrectedAMRFrame implements ICorrectedFrame
{
    /**
     * Number of speech bits in an AMR 4.75 kbps frame
     */
    public static final int FRAME_BITS = 95;

    /**
     * Length of the packed 95-bit speech frame in bytes
     */
    public static final int FRAME_LENGTH_BYTES = 12;

    /**
     * Length of a packed time slot of 432 type-4 bits in bytes
     */
    public static final int SLOT_LENGTH_BYTES = 54;

    /**
     * Length of a packed half slot (block) of 216 type-4 bits in bytes
     */
    public static final int HALF_SLOT_LENGTH_BYTES = 27;

    private final int[] mBits;
    private final boolean mBadFrame;
    private final int[] mErrors;

    private CorrectedAMRFrame(int[] bits, boolean badFrame, int errors)
    {
        mBits = bits;
        mBadFrame = badFrame;
        mErrors = new int[]{errors};
    }

    /**
     * Channel decodes a TCH/S time slot into its three AMR speech frames.
     *
     * @param slot 54 bytes containing the 432 type-4 bits of blocks 1 and 2, packed MSB first
     * @return the three speech frames, in time order
     * @throws IllegalArgumentException if the slot is null or shorter than 54 bytes
     */
    public static CorrectedAMRFrame[] correct(byte[] slot)
    {
        return correct(TetraSpeechChannelDecoder.toSoftBits(slot, TetraSpeechChannelDecoder.SLOT_BITS));
    }

    /**
     * Channel decodes a TCH/S time slot into its three AMR speech frames from soft bits.
     *
     * @param softBits 432 type-4 soft bits, in the range -127 to 127 where positive values are 0 bits
     * @return the three speech frames, in time order
     */
    public static CorrectedAMRFrame[] correct(int[] softBits)
    {
        return toFrames(TetraSpeechChannelDecoder.decodeSlot(TetraSpeechChannelDecoder.Codec.AMR, softBits));
    }

    /**
     * Channel decodes the second half slot (block 2) of a TCH/S time slot where the first half slot was stolen for
     * signalling.  Block 2 carries the first two frames (some of the second frame's bits are set to fixed values) and
     * the third frame is returned as a bad frame so that the speech decoder conceals it.
     *
     * @param block2 27 bytes containing the 216 type-4 bits of block 2, packed MSB first
     * @return the three speech frames, in time order, where the third frame is flagged as bad
     */
    public static CorrectedAMRFrame[] correctStolen(byte[] block2)
    {
        return correctStolen(TetraSpeechChannelDecoder.toSoftBits(block2, TetraSpeechChannelDecoder.BLOCK_BITS));
    }

    /**
     * Channel decodes the second half slot (block 2) soft bits of a TCH/S time slot where the first half slot was
     * stolen for signalling.
     *
     * @param softBits 216 type-4 soft bits of block 2, in the range -127 to 127 where positive values are 0 bits
     * @return the three speech frames, in time order, where the third frame is flagged as bad
     */
    public static CorrectedAMRFrame[] correctStolen(int[] softBits)
    {
        return toFrames(TetraSpeechChannelDecoder.decodeStolenSlot(TetraSpeechChannelDecoder.Codec.AMR, softBits));
    }

    /**
     * Creates a frame from 95 speech bits that the host application channel decoded.
     *
     * @param frame 12 bytes containing the 95 speech bits in TS 26.073 parameter order, packed MSB first
     * @param badFrame true if the frame failed the CRC check, so that the speech decoder conceals it
     * @return frame
     */
    public static CorrectedAMRFrame fromSpeechBits(byte[] frame, boolean badFrame)
    {
        return new CorrectedAMRFrame(CorrectedACELPFrame.unpack(frame, FRAME_BITS), badFrame, 0);
    }

    private static CorrectedAMRFrame[] toFrames(TetraSpeechChannelDecoder.Result result)
    {
        CorrectedAMRFrame[] frames = new CorrectedAMRFrame[result.getFrames().length];

        for(int x = 0; x < frames.length; x++)
        {
            frames[x] = new CorrectedAMRFrame(result.getFrames()[x], result.getBadFrames()[x], result.getBitErrors());
        }

        return frames;
    }

    /**
     * Speech bits (0 or 1) of the frame in the 3GPP TS 26.073 parameter order.
     *
     * @return copy of the 95 speech bits
     */
    public int[] getSpeechBits()
    {
        return mBits.clone();
    }

    /**
     * Indicates if the frame is bad (CRC check failed or frame stolen), so that the speech decoder conceals it.
     */
    public boolean isBadFrame()
    {
        return mBadFrame;
    }

    /**
     * Number of channel bit errors that were corrected in the protected classes of the time slot that carried this
     * frame.  All frames from a time slot share the count, and frames created from speech bits report 0.
     */
    @Override
    public int[] getErrors()
    {
        return mErrors;
    }

    @Override
    public int getErrorCountTotal()
    {
        return mErrors[0];
    }

    @Override
    public String toString()
    {
        return "AMR " + (mBadFrame ? "BAD FRAME" : "GOOD FRAME") + " ERRORS:" + mErrors[0];
    }
}
