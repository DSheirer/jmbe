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

import jmbe.JMBEAudioLibraryV3;
import jmbe.codec.acelp.ACELPAudioCodec;
import jmbe.codec.amr.AMRAudioCodec;
import jmbe.frame.CorrectedACELPFrame;
import jmbe.frame.CorrectedAMBEFrame;
import jmbe.frame.CorrectedAMRFrame;
import jmbe.iface.IAudioCodecV3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * ACELP and AMR codecs as provided by the version 3 library.
 */
public class AudioCodecTest
{
    @Test
    public void libraryProvidesAcelpAndAmrCodecs()
    {
        JMBEAudioLibraryV3 library = new JMBEAudioLibraryV3();
        assertTrue(library.supports("ACELP"));
        assertTrue(library.supports("AMR"));
        assertTrue(library.supports("IMBE"));
        assertTrue(library.getAudioConverterV3("ACELP") instanceof ACELPAudioCodec);
        assertTrue(library.getAudioConverterV3("AMR") instanceof AMRAudioCodec);
        assertTrue(library.getAudioConverterV2("ACELP") instanceof ACELPAudioCodec);
        assertTrue(library.getAudioConverter("AMR") instanceof AMRAudioCodec);
        assertEquals("ACELP", library.getAudioConverterV3("ACELP").getCodecName());
        assertEquals("AMR", library.getAudioConverterV3("AMR").getCodecName());
        assertTrue(library.getAudioConverterV3("ACELP").getFeatures().isEmpty());
    }

    @Test
    public void acelpAudioLengths()
    {
        IAudioCodecV3 codec = new JMBEAudioLibraryV3().getAudioConverterV3("ACELP");
        assertEquals(480, codec.getAudio(new byte[CorrectedACELPFrame.SLOT_LENGTH_BYTES]).length);
        assertEquals(480, codec.getAudio(new byte[CorrectedACELPFrame.HALF_SLOT_LENGTH_BYTES]).length);
        assertEquals(240, codec.getAudio(new byte[CorrectedACELPFrame.FRAME_LENGTH_BYTES]).length);
        assertEquals(240, codec.getAudio(CorrectedACELPFrame.fromSpeechBits(new byte[18], true)).length);
        assertEquals(240, codec.getAudioWithMetadata(CorrectedACELPFrame.fromSpeechBits(new byte[18], false))
            .getAudio().length);
    }

    @Test
    public void amrAudioLengths()
    {
        IAudioCodecV3 codec = new JMBEAudioLibraryV3().getAudioConverterV3("AMR");
        assertEquals(480, codec.getAudio(new byte[CorrectedAMRFrame.SLOT_LENGTH_BYTES]).length);
        assertEquals(480, codec.getAudio(new byte[CorrectedAMRFrame.HALF_SLOT_LENGTH_BYTES]).length);
        assertEquals(160, codec.getAudio(new byte[CorrectedAMRFrame.FRAME_LENGTH_BYTES]).length);
        assertEquals(160, codec.getAudio(CorrectedAMRFrame.fromSpeechBits(new byte[12], true)).length);
    }

    @Test
    public void codecAudioMatchesChannelDecodedFrames()
    {
        //Decoding a slot through the codec equals decoding its channel decoded frames
        byte[] slot = TestData.fromHex(ChannelDecoderTest.AMR_SLOTS.substring(0, 108));
        float[] slotAudio = new AMRAudioCodec().getAudio(slot);

        AMRAudioCodec codec = new AMRAudioCodec();
        CorrectedAMRFrame[] frames = CorrectedAMRFrame.correct(slot);

        for(int x = 0; x < frames.length; x++)
        {
            float[] frameAudio = codec.getAudio(frames[x]);

            for(int sample = 0; sample < frameAudio.length; sample++)
            {
                assertEquals(slotAudio[x * 160 + sample], frameAudio[sample], 0.0f);
            }
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void unsupportedFrameLengthIsRejected()
    {
        new ACELPAudioCodec().getAudio(new byte[20]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void unsupportedFrameTypeIsRejected()
    {
        new AMRAudioCodec().getAudio(CorrectedAMBEFrame.correct(new byte[9]));
    }

    @Test(expected = IllegalArgumentException.class)
    public void featuresAreRejected()
    {
        new ACELPAudioCodec().setFeature(IAudioCodecV3.FEATURE_AUTOMATIC_GAIN_CONTROL, true);
    }
}
