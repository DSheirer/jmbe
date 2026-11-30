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
 * TETRA ACELP (4567 bps) 30 ms speech frame of 137 bits after channel decoding, with its bad frame indicator.
 *
 * A TETRA speech traffic channel (TCH/S) time slot carries two ACELP frames in 432 type-4 bits (the descrambled
 * type-5 bits of blocks 1 and 2).  Use correct() to channel decode a time slot, or correctStolen() to channel decode
 * the second half slot (block 2) when the first half slot was stolen for signalling.  Use fromSpeechBits() for a
 * frame that was channel decoded by the host application.
 */
public class CorrectedACELPFrame implements ICorrectedFrame
{
    /**
     * Number of speech bits in an ACELP frame
     */
    public static final int FRAME_BITS = 137;

    /**
     * Length of the packed 137-bit speech frame in bytes
     */
    public static final int FRAME_LENGTH_BYTES = 18;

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

    private CorrectedACELPFrame(int[] bits, boolean badFrame, int errors)
    {
        mBits = bits;
        mBadFrame = badFrame;
        mErrors = new int[]{errors};
    }

    /**
     * Channel decodes a TCH/S time slot into its two ACELP speech frames.
     *
     * @param slot 54 bytes containing the 432 type-4 bits of blocks 1 and 2, packed MSB first
     * @return the two speech frames, in time order
     * @throws IllegalArgumentException if the slot is null or shorter than 54 bytes
     */
    public static CorrectedACELPFrame[] correct(byte[] slot)
    {
        return correct(TetraSpeechChannelDecoder.toSoftBits(slot, TetraSpeechChannelDecoder.SLOT_BITS));
    }

    /**
     * Channel decodes a TCH/S time slot into its two ACELP speech frames from soft bits.
     *
     * @param softBits 432 type-4 soft bits, in the range -127 to 127 where positive values are 0 bits
     * @return the two speech frames, in time order
     */
    public static CorrectedACELPFrame[] correct(int[] softBits)
    {
        return toFrames(TetraSpeechChannelDecoder.decodeSlot(TetraSpeechChannelDecoder.Codec.ACELP, softBits));
    }

    /**
     * Channel decodes the second half slot (block 2) of a TCH/S time slot where the first half slot was stolen for
     * signalling.  The first frame is returned as a bad frame so that the speech decoder conceals it.
     *
     * @param block2 27 bytes containing the 216 type-4 bits of block 2, packed MSB first
     * @return the two speech frames, in time order, where the first frame is flagged as bad
     */
    public static CorrectedACELPFrame[] correctStolen(byte[] block2)
    {
        return correctStolen(TetraSpeechChannelDecoder.toSoftBits(block2, TetraSpeechChannelDecoder.BLOCK_BITS));
    }

    /**
     * Channel decodes the second half slot (block 2) soft bits of a TCH/S time slot where the first half slot was
     * stolen for signalling.
     *
     * @param softBits 216 type-4 soft bits of block 2, in the range -127 to 127 where positive values are 0 bits
     * @return the two speech frames, in time order, where the first frame is flagged as bad
     */
    public static CorrectedACELPFrame[] correctStolen(int[] softBits)
    {
        return toFrames(TetraSpeechChannelDecoder.decodeStolenSlot(TetraSpeechChannelDecoder.Codec.ACELP, softBits));
    }

    /**
     * Creates a frame from 137 speech bits that the host application channel decoded.
     *
     * @param frame 18 bytes containing the 137 speech bits, packed MSB first
     * @param badFrame true if the frame failed the CRC check, so that the speech decoder conceals it
     * @return frame
     */
    public static CorrectedACELPFrame fromSpeechBits(byte[] frame, boolean badFrame)
    {
        return new CorrectedACELPFrame(unpack(frame, FRAME_BITS), badFrame, 0);
    }

    private static CorrectedACELPFrame[] toFrames(TetraSpeechChannelDecoder.Result result)
    {
        CorrectedACELPFrame[] frames = new CorrectedACELPFrame[result.getFrames().length];

        for(int x = 0; x < frames.length; x++)
        {
            frames[x] = new CorrectedACELPFrame(result.getFrames()[x], result.getBadFrames()[x],
                result.getBitErrors());
        }

        return frames;
    }

    /**
     * Unpacks MSB first packed bits into an array of 0 and 1 values.
     */
    static int[] unpack(byte[] data, int bitCount)
    {
        if(data == null || data.length * 8 < bitCount)
        {
            throw new IllegalArgumentException("Frame must contain at least " + bitCount + " bits");
        }

        int[] bits = new int[bitCount];

        for(int x = 0; x < bitCount; x++)
        {
            bits[x] = (data[x / 8] >> (7 - (x % 8))) & 1;
        }

        return bits;
    }

    /**
     * Speech bits (0 or 1) of the frame in the ETSI EN 300 395-2 parameter order.
     *
     * @return copy of the 137 speech bits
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
     * frame.  Both frames from a time slot share the count, and frames created from speech bits report 0.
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
        return "ACELP " + (mBadFrame ? "BAD FRAME" : "GOOD FRAME") + " ERRORS:" + mErrors[0];
    }
}
