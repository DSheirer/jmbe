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

import java.util.List;
import jmbe.audio.AudioWithMetadata;
import jmbe.frame.CorrectedTetrapolFrame;
import jmbe.frame.ICorrectedFrame;
import jmbe.iface.IAudioCodecV3;
import jmbe.iface.IAudioWithMetadata;

/**
 * Experimental TETRAPOL 6 kbit/s RP-CELP decoder. Each 15-byte channel decoded speech segment
 * (v0 first, MSB first) produces 160 samples at 8 kHz. Use a separate instance for each call.
 * PAS 0001-7 omits the LAR tables and bit ranking. See the TETRAPOL notes for the estimates used.
 */
public final class TetrapolAudioCodec implements IAudioCodecV3
{
    public static final String CODEC_NAME = "TETRAPOL";
    private final RPCELPDecoder mDecoder = new RPCELPDecoder();

    @Override
    public String getCodecName()
    {
        return CODEC_NAME;
    }

    @Override
    public float[] getAudio(byte[] frameData)
    {
        return getAudio(CorrectedTetrapolFrame.fromSpeechBits(frameData, false));
    }

    @Override
    public float[] getAudio(ICorrectedFrame frame)
    {
        if(!(frame instanceof CorrectedTetrapolFrame speech))
        {
            throw new IllegalArgumentException("Expected a CorrectedTetrapolFrame");
        }

        //Do not propagate corrupt pitch history into the next frame.
        if(speech.isBadFrame())
        {
            reset();
            return new float[RPCELPDecoder.FRAME_SAMPLES];
        }

        return mDecoder.decode(speech.getSpeechBits());
    }

    @Override
    public IAudioWithMetadata getAudioWithMetadata(byte[] data)
    {
        return AudioWithMetadata.create(getAudio(data));
    }

    @Override
    public IAudioWithMetadata getAudioWithMetadata(ICorrectedFrame frame)
    {
        return AudioWithMetadata.create(getAudio(frame));
    }

    @Override
    public void reset()
    {
        mDecoder.reset();
    }

    @Override
    public List<String> getFeatures()
    {
        return List.of();
    }

    @Override
    public void setFeature(String feature, Object value)
    {
        throw new IllegalArgumentException("Unsupported feature: " + feature);
    }
}
