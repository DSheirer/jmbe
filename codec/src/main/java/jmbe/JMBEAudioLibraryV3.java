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

package jmbe;

import jmbe.codec.acelp.ACELPAudioCodec;
import jmbe.codec.ambe.AMBEAudioCodec;
import jmbe.codec.ambe.AMBEAudioCodecV3;
import jmbe.codec.ambe.DStarAudioCodec;
import jmbe.codec.ambe.DStarAudioCodecV3;
import jmbe.codec.amr.AMRAudioCodec;
import jmbe.codec.imbe.IMBEAudioCodec;
import jmbe.codec.imbe.IMBEAudioCodecV3;
import jmbe.codec.imbe.ProVoiceIMBEAudioCodec;
import jmbe.codec.imbe.ProVoiceIMBEAudioCodecV3;
import jmbe.codec.tetrapol.TetrapolAudioCodec;
import jmbe.iface.IAudioCodec;
import jmbe.iface.IAudioCodecLibraryV3;
import jmbe.iface.IAudioCodecV2;
import jmbe.iface.IAudioCodecV3;

/**
 * JMBE audio library version 3 providing IAudioCodecV3 implementations that can synthesize audio from frames that
 * the host application has already error corrected.
 *
 * Version 3 adds the TETRA ACELP (ACELP), AMR 4.75 kbps (AMR) and experimental TETRAPOL RP-CELP
 * (TETRAPOL) codecs. These codecs are only available from this class.
 *
 * Note: JMBEAudioLibrary and JMBEAudioLibraryV2 must not reference the version 3 classes so that the library still
 * loads in host applications built against an older api.
 */
public class JMBEAudioLibraryV3 extends JMBEAudioLibraryV2 implements IAudioCodecLibraryV3
{
    @Override
    public boolean supports(String codecName)
    {
        return isVersion3Codec(codecName) || (codecName != null && super.supports(codecName));
    }

    @Override
    public IAudioCodec getAudioConverter(String codec)
    {
        return isVersion3Codec(codec) ? getAudioConverterV3(codec) : super.getAudioConverter(codec);
    }

    @Override
    public IAudioCodecV2 getAudioConverterV2(String codec)
    {
        return isVersion3Codec(codec) ? getAudioConverterV3(codec) : super.getAudioConverterV2(codec);
    }

    @Override
    public IAudioCodecV3 getAudioConverterV3(String codec)
    {
        switch (codec)
        {
            case IMBEAudioCodec.CODEC_NAME:
                return new IMBEAudioCodecV3();
            case AMBEAudioCodec.CODEC_NAME:
                return new AMBEAudioCodecV3();
            case DStarAudioCodec.CODEC_NAME:
                return new DStarAudioCodecV3();
            case ProVoiceIMBEAudioCodec.CODEC_NAME:
                return new ProVoiceIMBEAudioCodecV3();
            case ACELPAudioCodec.CODEC_NAME:
                return new ACELPAudioCodec();
            case AMRAudioCodec.CODEC_NAME:
                return new AMRAudioCodec();
            case TetrapolAudioCodec.CODEC_NAME:
                return new TetrapolAudioCodec();
            default:
                throw new IllegalArgumentException("Unsupported CODEC:" + (codec != null ? codec : "(null)"));
        }
    }

    /**
     * Indicates if the codec is only available from the version 3 library.
     */
    private static boolean isVersion3Codec(String codec)
    {
        return ACELPAudioCodec.CODEC_NAME.equals(codec) || AMRAudioCodec.CODEC_NAME.equals(codec) ||
            TetrapolAudioCodec.CODEC_NAME.equals(codec);
    }
}
