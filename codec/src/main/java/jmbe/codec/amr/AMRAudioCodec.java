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

package jmbe.codec.amr;

import java.util.Collections;
import java.util.List;
import jmbe.audio.AudioWithMetadata;
import jmbe.frame.CorrectedAMRFrame;
import jmbe.frame.ICorrectedFrame;
import jmbe.iface.IAudioCodecV3;
import jmbe.iface.IAudioWithMetadata;

/**
 * AMR 4.75 kbps audio codec, as used on the TETRA speech traffic channel (ETSI EN 300 395-2 clause 9).  Decodes
 * 20 ms AMR 4.75 kbps (MR475) speech frames to 8 kHz audio using a bit exact implementation of the 3GPP TS 26.073
 * reference decoder.  Other AMR modes and DTX (SID) frames aren't supported.
 *
 * The getAudio(byte[]) methods accept:
 * <ul>
 *     <li>54 bytes: a TETRA TCH/S time slot of 432 type-4 bits (blocks 1 and 2), returning 480 samples for its three
 *     frames</li>
 *     <li>27 bytes: block 2 of a time slot whose block 1 was stolen for signalling, returning 480 samples where the
 *     third frame is concealed</li>
 *     <li>12 bytes: one channel decoded 95-bit speech frame in TS 26.073 parameter order, returning 160 samples</li>
 * </ul>
 * All bits are packed MSB first.  The getAudio(ICorrectedFrame) methods accept a CorrectedAMRFrame and return 160
 * samples.
 */
public class AMRAudioCodec implements IAudioCodecV3
{
    public static final String CODEC_NAME = "AMR";
    private static final float AUDIO_SCALAR_16_BITS_SIGNED = 1.00f / (float)Short.MAX_VALUE;

    private final AMRDecoder mDecoder = new AMRDecoder();
    private final int[] mPcm = new int[AMRDecoder.FRAME_SAMPLES];

    @Override
    public String getCodecName()
    {
        return CODEC_NAME;
    }

    @Override
    public float[] getAudio(byte[] frameData)
    {
        if(frameData == null)
        {
            throw new IllegalArgumentException("AMR frame data can't be null");
        }

        return switch(frameData.length)
        {
            case CorrectedAMRFrame.SLOT_LENGTH_BYTES -> getAudio(CorrectedAMRFrame.correct(frameData));
            case CorrectedAMRFrame.HALF_SLOT_LENGTH_BYTES -> getAudio(CorrectedAMRFrame.correctStolen(frameData));
            case CorrectedAMRFrame.FRAME_LENGTH_BYTES -> decode(CorrectedAMRFrame.fromSpeechBits(frameData, false));
            default -> throw new IllegalArgumentException("Unsupported AMR frame data length: " +
                frameData.length + " bytes.  Expected " + CorrectedAMRFrame.SLOT_LENGTH_BYTES + ", " +
                CorrectedAMRFrame.HALF_SLOT_LENGTH_BYTES + " or " + CorrectedAMRFrame.FRAME_LENGTH_BYTES);
        };
    }

    @Override
    public IAudioWithMetadata getAudioWithMetadata(byte[] frameData)
    {
        return AudioWithMetadata.create(getAudio(frameData));
    }

    @Override
    public float[] getAudio(ICorrectedFrame frame)
    {
        if(frame instanceof CorrectedAMRFrame amrFrame)
        {
            return decode(amrFrame);
        }

        throw new IllegalArgumentException("Unsupported frame type for AMR: " +
            (frame != null ? frame.getClass().getName() : "(null)"));
    }

    @Override
    public IAudioWithMetadata getAudioWithMetadata(ICorrectedFrame frame)
    {
        return AudioWithMetadata.create(getAudio(frame));
    }

    /**
     * Decodes the frames in time order into one audio buffer.
     */
    private float[] getAudio(CorrectedAMRFrame[] frames)
    {
        float[] audio = new float[frames.length * AMRDecoder.FRAME_SAMPLES];

        for(int x = 0; x < frames.length; x++)
        {
            System.arraycopy(decode(frames[x]), 0, audio, x * AMRDecoder.FRAME_SAMPLES, AMRDecoder.FRAME_SAMPLES);
        }

        return audio;
    }

    /**
     * Decodes one frame to 160 audio samples scaled to the range -1.0 to 1.0.
     */
    private float[] decode(CorrectedAMRFrame frame)
    {
        mDecoder.decode(frame.getSpeechBits(), frame.isBadFrame(), mPcm);
        float[] audio = new float[AMRDecoder.FRAME_SAMPLES];

        for(int x = 0; x < audio.length; x++)
        {
            audio[x] = mPcm[x] * AUDIO_SCALAR_16_BITS_SIGNED;
        }

        return audio;
    }

    /**
     * Resets the decoder for a new call.
     */
    @Override
    public void reset()
    {
        mDecoder.reset();
    }

    /**
     * The AMR codec doesn't support any features.
     *
     * @throws IllegalArgumentException for all features
     */
    @Override
    public void setFeature(String feature, Object value) throws IllegalArgumentException
    {
        throw new IllegalArgumentException("Unsupported feature: " + feature);
    }

    @Override
    public List<String> getFeatures()
    {
        return Collections.emptyList();
    }
}
