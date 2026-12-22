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

import jmbe.codec.ambe.tone.ToneParameters;

/**
 * Synthesizer producing 8 kHz 16-bit audio from D-STAR (AMBE 3600 x 2400) frames
 */
public class DStarSynthesizer extends AMBESynthesizer
{
    @Override
    protected AMBEModelParameters createDefaultParameters()
    {
        return new DStarModelParameters();
    }

    /**
     * Generates tone audio, clipped to full scale because high volume dual tones exceed it.
     */
    @Override
    public float[] getTone(ToneParameters toneParameters)
    {
        float[] samples = super.getTone(toneParameters);

        for(int x = 0; x < samples.length; x++)
        {
            samples[x] = Math.max(-1.0f, Math.min(1.0f, samples[x]));
        }

        return samples;
    }
}
