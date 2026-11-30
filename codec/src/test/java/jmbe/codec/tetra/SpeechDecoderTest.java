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

import java.util.Set;
import java.util.zip.CRC32;
import jmbe.codec.acelp.ACELPDecoder;
import jmbe.codec.amr.AMRDecoder;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Bit exactness of the ACELP and AMR 4.75 speech decoders against the reference C decoders, using pseudo random
 * frames that include bad frames at the start of the call and during the call.
 */
public class SpeechDecoderTest
{
    /**
     * CRC32 of the 16-bit PCM produced by the ETSI ACELP reference decoder (sdecoder) for the test frames.
     */
    private static final long ACELP_PCM_CRC32 = 0xA9504DFEL;

    /**
     * CRC32 of the 16-bit PCM produced by the 3GPP TS 26.073 reference decoder for the test frames.
     */
    private static final long AMR_PCM_CRC32 = 0x0EF68CCBL;

    @Test
    public void acelpMatchesReferenceDecoder()
    {
        TestData.BitGenerator generator = new TestData.BitGenerator(75);
        Set<Integer> badFrames = Set.of(0, 7, 20, 21, 22, 45);
        ACELPDecoder decoder = new ACELPDecoder();
        int[] pcm = new int[ACELPDecoder.FRAME_SAMPLES];
        CRC32 crc = new CRC32();

        for(int frame = 0; frame < 60; frame++)
        {
            decoder.decode(generator.next(ACELPDecoder.FRAME_BITS), badFrames.contains(frame), pcm);
            TestData.update(crc, pcm, pcm.length);
        }

        assertEquals(ACELP_PCM_CRC32, crc.getValue());
    }

    @Test
    public void amrMatchesReferenceDecoder()
    {
        TestData.BitGenerator generator = new TestData.BitGenerator(475);
        //Bad frames at the start of the call exercise the comfort noise (DTX) path of the decoder
        Set<Integer> badFrames = Set.of(0, 1, 2, 30, 50, 51, 52, 53, 90);
        AMRDecoder decoder = new AMRDecoder();
        int[] pcm = new int[AMRDecoder.FRAME_SAMPLES];
        CRC32 crc = new CRC32();

        for(int frame = 0; frame < 120; frame++)
        {
            decoder.decode(generator.next(AMRDecoder.FRAME_BITS), badFrames.contains(frame), pcm);
            TestData.update(crc, pcm, pcm.length);
        }

        assertEquals(AMR_PCM_CRC32, crc.getValue());
    }

    @Test
    public void resetRestoresInitialState()
    {
        ACELPDecoder acelp = new ACELPDecoder();
        AMRDecoder amr = new AMRDecoder();
        int[] acelpPcm = new int[ACELPDecoder.FRAME_SAMPLES];
        int[] amrPcm = new int[AMRDecoder.FRAME_SAMPLES];

        for(int pass = 0; pass < 2; pass++)
        {
            TestData.BitGenerator acelpBits = new TestData.BitGenerator(75);
            TestData.BitGenerator amrBits = new TestData.BitGenerator(475);
            CRC32 acelpCrc = new CRC32();
            CRC32 amrCrc = new CRC32();

            for(int frame = 0; frame < 60; frame++)
            {
                acelp.decode(acelpBits.next(ACELPDecoder.FRAME_BITS), Set.of(0, 7, 20, 21, 22, 45).contains(frame),
                    acelpPcm);
                TestData.update(acelpCrc, acelpPcm, acelpPcm.length);
            }

            for(int frame = 0; frame < 120; frame++)
            {
                amr.decode(amrBits.next(AMRDecoder.FRAME_BITS),
                    Set.of(0, 1, 2, 30, 50, 51, 52, 53, 90).contains(frame), amrPcm);
                TestData.update(amrCrc, amrPcm, amrPcm.length);
            }

            assertEquals("ACELP pass " + pass, ACELP_PCM_CRC32, acelpCrc.getValue());
            assertEquals("AMR pass " + pass, AMR_PCM_CRC32, amrCrc.getValue());
            acelp.reset();
            amr.reset();
        }
    }
}
