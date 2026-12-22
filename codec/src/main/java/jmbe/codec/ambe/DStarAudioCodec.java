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

package jmbe.codec.ambe;

/**
 * Audio converter for D-STAR AMBE frames encoded at 3600 bps with 2400 bps data and 1200 bps FEC.
 *
 * See {@link DStarFrame} for the frame byte layout.
 */
public class DStarAudioCodec extends AMBEAudioCodecV2
{
    public static final String CODEC_NAME = "AMBE 3600 x 2400";

    public DStarAudioCodec()
    {
        super(new DStarSynthesizer());
    }

    @Override
    protected IAMBEFrame createFrame(byte[] frameData)
    {
        return new DStarFrame(frameData);
    }

    @Override
    public String getCodecName()
    {
        return CODEC_NAME;
    }
}
