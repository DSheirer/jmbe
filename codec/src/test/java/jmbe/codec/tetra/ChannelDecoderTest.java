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

package jmbe.codec.tetra;

import java.util.Arrays;
import jmbe.frame.CorrectedACELPFrame;
import jmbe.frame.CorrectedAMRFrame;
import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * TETRA speech traffic channel decoding of time slots produced by the ETSI reference channel encoder (ccoder) from
 * pseudo random speech frames.
 */
public class ChannelDecoderTest
{
    /**
     * Six ACELP time slots (432 type-4 bits each) encoded from 12 frames of BitGenerator(300) bits
     */
    private static final String ACELP_SLOTS = "5B0E5BB25AEFEF7EC2CA4300694415BE171A61A92A46AAFED1EBE3EF11672DECF1A73" +
        "D2A9E7C4FCED71F78FE3AF912B68D5386B33E9EE93A7BA0910C2B46B2200BA0EECA6B740E1A7A71BF5B40C3D5637884A9C8B13B70FD8FDD37" +
        "A0691FD7C7D2C93C004DFCD7CC120FE0164728C88E1E40FC3B405D13E6A01D8CD4546B6A0A62B0E34E7339A16D72A66444C93F2BE424296B1" +
        "EC8C6A29C94F8CD16D7BE2F7CFDEBE9C21AE8ACC0A0AD02A09A7B573B03D273F7DF38CB7111499003CC9065F96240153F8718CCF805578C61" +
        "BAE134F8A6FC6C5E289D0CE88E7491A62F965E6F3F6727A1E75F676BE8C26E245E9A9D6A9C3AFEB846E4C30EEF18B1DF7260A8BB2407CACB3" +
        "2081A7A3A5EB52C5665954D96FDD2E8291B1C77A4662A0F8D8BBF7ACF3DF81726FD9EB7ED8026D61BAEAB34D13FABF89660E86F7D3B7ACC24" +
        "BA8788D1C12213";

    /**
     * Block 2 of the third ACELP time slot when its block 1 is stolen
     */
    private static final String ACELP_STOLEN_BLOCK2 = "427A9513E7B3A8C37CB3AFFDA557E6FCED78804AD6E42B4CFB541A";

    /**
     * Six AMR time slots (432 type-4 bits each) encoded from 18 frames of BitGenerator(395) bits
     */
    static final String AMR_SLOTS = "F8D560EEEFA0CD852A2A62949DBC530E748EB425CA6A1BDE6AA484262445C40ED2F6868F" +
        "438E1BDBCD8BBA14C1283F9D211BD87E88C2754ACA19F00BB41C9BCE8CB5FF9F73D57BDF86B7B13B79EADE9DA19D0A44E572B9E198FB39C504" +
        "420DF0A902CD6A4EA5E25FBC08EC924FA37CBAF99789DF155D16BCE35D12D6641B74B8328A60DD1B42CA717EDDE777BDC63CE776FB7AD7CD57" +
        "50D0BB08D515843A87464909C2F72B60522DD9AC30AFB760A71C30ECF8071959B5C0513C0057F3EB6B64A50448A69796843440D9767D227E83" +
        "A5918B13D90F294D99C175DA7B7AE9503C3C67707DFE7D3D5D016B0EBAA4D864FBD9319C91883BF3398BCD9DFF843EB839201B0BABB97D3239" +
        "DAEE891E3BC5568A270BD71FE985B2A12B10C6466A1047D669997A4AB989E30C989A78BFCCA2962DDEC9718FCDBFC4AA1C48AC2A0AE0426A71" +
        "F04BAF";

    /**
     * Block 2 of the third AMR time slot when its block 1 is stolen
     */
    private static final String AMR_STOLEN_BLOCK2 = "22E480EAC3786F57534D11BC8791C3FFEC37E87D7F8E1AE6EF231A";

    /**
     * AMR speech bits 62 - 95 of the second frame are fixed values when block 1 is stolen
     */
    private static final int[] AMR_STOLEN_FIXED_BITS = {1, 0, 0, 0, 0, 1, 0, 1, 0, 0, 1, 1, 1, 1, 0, 1, 0, 0, 1, 1, 0,
        1, 0, 0, 0, 1, 1, 1, 0, 0, 1, 0, 0, 1};

    private static int[][] acelpFrames()
    {
        TestData.BitGenerator generator = new TestData.BitGenerator(300);
        int[][] frames = new int[12][];

        for(int x = 0; x < frames.length; x++)
        {
            frames[x] = generator.next(CorrectedACELPFrame.FRAME_BITS);
        }

        return frames;
    }

    private static int[][] amrFrames()
    {
        TestData.BitGenerator generator = new TestData.BitGenerator(395);
        int[][] frames = new int[18][];

        for(int x = 0; x < frames.length; x++)
        {
            frames[x] = generator.next(CorrectedAMRFrame.FRAME_BITS);
        }

        return frames;
    }

    private static byte[] slot(String slots, int index)
    {
        byte[] all = TestData.fromHex(slots);
        return Arrays.copyOfRange(all, index * 54, (index + 1) * 54);
    }

    @Test
    public void acelpSlotsDecodeToSpeechFrames()
    {
        int[][] expected = acelpFrames();

        for(int slot = 0; slot < 6; slot++)
        {
            CorrectedACELPFrame[] frames = CorrectedACELPFrame.correct(slot(ACELP_SLOTS, slot));
            assertEquals(2, frames.length);

            for(int x = 0; x < 2; x++)
            {
                assertArrayEquals("slot " + slot + " frame " + x, expected[slot * 2 + x], frames[x].getSpeechBits());
                assertFalse(frames[x].isBadFrame());
                assertEquals(0, frames[x].getErrorCountTotal());
            }
        }
    }

    @Test
    public void amrSlotsDecodeToSpeechFrames()
    {
        int[][] expected = amrFrames();

        for(int slot = 0; slot < 6; slot++)
        {
            CorrectedAMRFrame[] frames = CorrectedAMRFrame.correct(slot(AMR_SLOTS, slot));
            assertEquals(3, frames.length);

            for(int x = 0; x < 3; x++)
            {
                assertArrayEquals("slot " + slot + " frame " + x, expected[slot * 3 + x], frames[x].getSpeechBits());
                assertFalse(frames[x].isBadFrame());
                assertEquals(0, frames[x].getErrorCountTotal());
            }
        }
    }

    @Test
    public void channelBitErrorsAreCorrectedAndCounted()
    {
        //Type-4 bits that de-interleave into the convolutionally coded classes 1 and 2
        int[] errorBits = {200, 250, 300};

        byte[] acelpSlot = slot(ACELP_SLOTS, 1);
        byte[] amrSlot = slot(AMR_SLOTS, 1);

        for(int bit : errorBits)
        {
            TestData.flip(acelpSlot, bit);
            TestData.flip(amrSlot, bit);
        }

        CorrectedACELPFrame[] acelp = CorrectedACELPFrame.correct(acelpSlot);
        int[][] acelpExpected = acelpFrames();
        assertArrayEquals(acelpExpected[2], acelp[0].getSpeechBits());
        assertArrayEquals(acelpExpected[3], acelp[1].getSpeechBits());
        assertFalse(acelp[0].isBadFrame());
        assertEquals(errorBits.length, acelp[0].getErrorCountTotal());

        CorrectedAMRFrame[] amr = CorrectedAMRFrame.correct(amrSlot);
        int[][] amrExpected = amrFrames();

        for(int x = 0; x < 3; x++)
        {
            assertArrayEquals(amrExpected[3 + x], amr[x].getSpeechBits());
            assertFalse(amr[x].isBadFrame());
            assertEquals(errorBits.length, amr[x].getErrorCountTotal());
        }
    }

    @Test
    public void corruptSlotsAreBadFrames()
    {
        byte[] acelpSlot = slot(ACELP_SLOTS, 0);
        byte[] amrSlot = slot(AMR_SLOTS, 0);

        //A burst of errors that the convolutional code can't correct
        for(int bit = 96; bit < 432; bit += 3)
        {
            TestData.flip(acelpSlot, bit);
            TestData.flip(amrSlot, bit);
        }

        for(CorrectedACELPFrame frame : CorrectedACELPFrame.correct(acelpSlot))
        {
            assertTrue(frame.isBadFrame());
        }

        for(CorrectedAMRFrame frame : CorrectedAMRFrame.correct(amrSlot))
        {
            assertTrue(frame.isBadFrame());
        }
    }

    @Test
    public void acelpStolenSlotDecodesSecondFrame()
    {
        CorrectedACELPFrame[] frames = CorrectedACELPFrame.correctStolen(TestData.fromHex(ACELP_STOLEN_BLOCK2));
        assertEquals(2, frames.length);
        assertTrue("stolen first frame", frames[0].isBadFrame());
        assertFalse(frames[1].isBadFrame());
        assertArrayEquals(acelpFrames()[5], frames[1].getSpeechBits());
    }

    @Test
    public void amrStolenSlotDecodesFirstTwoFrames()
    {
        CorrectedAMRFrame[] frames = CorrectedAMRFrame.correctStolen(TestData.fromHex(AMR_STOLEN_BLOCK2));
        int[][] expected = amrFrames();
        assertEquals(3, frames.length);
        assertFalse(frames[0].isBadFrame());
        assertFalse(frames[1].isBadFrame());
        assertTrue("stolen third frame", frames[2].isBadFrame());
        assertArrayEquals(expected[6], frames[0].getSpeechBits());

        int[] second = frames[1].getSpeechBits();
        assertArrayEquals(Arrays.copyOf(expected[7], 61), Arrays.copyOf(second, 61));
        assertArrayEquals(AMR_STOLEN_FIXED_BITS, Arrays.copyOfRange(second, 61, 95));
    }

    @Test
    public void speechBitsRoundTrip()
    {
        int[] acelp = acelpFrames()[0];
        CorrectedACELPFrame acelpFrame = CorrectedACELPFrame.fromSpeechBits(TestData.pack(acelp), true);
        assertArrayEquals(acelp, acelpFrame.getSpeechBits());
        assertTrue(acelpFrame.isBadFrame());

        int[] amr = amrFrames()[0];
        CorrectedAMRFrame amrFrame = CorrectedAMRFrame.fromSpeechBits(TestData.pack(amr), false);
        assertArrayEquals(amr, amrFrame.getSpeechBits());
        assertFalse(amrFrame.isBadFrame());
    }

    @Test(expected = IllegalArgumentException.class)
    public void shortSlotIsRejected()
    {
        CorrectedACELPFrame.correct(new byte[53]);
    }
}
