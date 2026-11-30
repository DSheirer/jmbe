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

package jmbe.codec.acelp;

import java.util.Collections;
import java.util.List;
import jmbe.audio.AudioWithMetadata;
import jmbe.frame.CorrectedACELPFrame;
import jmbe.frame.ICorrectedFrame;
import jmbe.iface.IAudioCodecV3;
import jmbe.iface.IAudioWithMetadata;

/**
 * TETRA ACELP (ETSI EN 300 395-2) audio codec.  Decodes 30 ms ACELP speech frames to 8 kHz audio using a bit exact
 * implementation of the ETSI reference decoder.
 *
 * The getAudio(byte[]) methods accept:
 * <ul>
 *     <li>54 bytes: a TCH/S time slot of 432 type-4 bits (blocks 1 and 2), returning 480 samples for its two frames</li>
 *     <li>27 bytes: block 2 of a time slot whose block 1 was stolen for signalling, returning 480 samples where the
 *     stolen first frame is concealed</li>
 *     <li>18 bytes: one channel decoded 137-bit speech frame, returning 240 samples</li>
 * </ul>
 * All bits are packed MSB first.  The getAudio(ICorrectedFrame) methods accept a CorrectedACELPFrame and return 240
 * samples.
 */
public class ACELPAudioCodec implements IAudioCodecV3
{
    public static final String CODEC_NAME = "ACELP";
    private static final float AUDIO_SCALAR_16_BITS_SIGNED = 1.00f / (float)Short.MAX_VALUE;

    private final ACELPDecoder mDecoder = new ACELPDecoder();
    private final int[] mPcm = new int[ACELPDecoder.FRAME_SAMPLES];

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
            throw new IllegalArgumentException("ACELP frame data can't be null");
        }

        return switch(frameData.length)
        {
            case CorrectedACELPFrame.SLOT_LENGTH_BYTES -> getAudio(CorrectedACELPFrame.correct(frameData));
            case CorrectedACELPFrame.HALF_SLOT_LENGTH_BYTES -> getAudio(CorrectedACELPFrame.correctStolen(frameData));
            case CorrectedACELPFrame.FRAME_LENGTH_BYTES -> decode(CorrectedACELPFrame.fromSpeechBits(frameData, false));
            default -> throw new IllegalArgumentException("Unsupported ACELP frame data length: " +
                frameData.length + " bytes.  Expected " + CorrectedACELPFrame.SLOT_LENGTH_BYTES + ", " +
                CorrectedACELPFrame.HALF_SLOT_LENGTH_BYTES + " or " + CorrectedACELPFrame.FRAME_LENGTH_BYTES);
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
        if(frame instanceof CorrectedACELPFrame acelpFrame)
        {
            return decode(acelpFrame);
        }

        throw new IllegalArgumentException("Unsupported frame type for ACELP: " +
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
    private float[] getAudio(CorrectedACELPFrame[] frames)
    {
        float[] audio = new float[frames.length * ACELPDecoder.FRAME_SAMPLES];

        for(int x = 0; x < frames.length; x++)
        {
            System.arraycopy(decode(frames[x]), 0, audio, x * ACELPDecoder.FRAME_SAMPLES, ACELPDecoder.FRAME_SAMPLES);
        }

        return audio;
    }

    /**
     * Decodes one frame to 240 audio samples scaled to the range -1.0 to 1.0.
     */
    private float[] decode(CorrectedACELPFrame frame)
    {
        mDecoder.decode(frame.getSpeechBits(), frame.isBadFrame(), mPcm);
        float[] audio = new float[ACELPDecoder.FRAME_SAMPLES];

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
     * The ACELP codec doesn't support any features.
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
