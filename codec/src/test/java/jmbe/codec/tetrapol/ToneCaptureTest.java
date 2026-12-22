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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Optional spectral regression on brmlab's voice_tones. See docs/TETRAPOL.md. */
public class ToneCaptureTest
{
    @Test
    public void toneSequence() throws IOException
    {
        String path = System.getenv("JMBE_TETRAPOL_TONES");
        assumeTrue(path != null && !path.isBlank());
        List<String> frames = Files.readAllLines(Path.of(path));
        assertEquals(790, frames.size());
        TetrapolAudioCodec codec = new TetrapolAudioCodec();
        int clipped = 0;
        double[] energy = new double[7];
        double[] toneEnergy = new double[7];

        for(int i = 0; i < frames.size(); i++)
        {
            String line = frames.get(i);
            assertTrue(line.matches("[01]{20}_[01]{100}"));
            String bits = line.replace("_", "");
            byte[] data = new byte[15];
            for(int j = 0; j < data.length; j++)
            {
                data[j] = (byte)Integer.parseInt(bits.substring(j * 8, j * 8 + 8), 2);
            }
            float[] audio = codec.getAudio(data);
            for(float sample: audio)
            {
                if(sample <= -1 || sample >= 4095 / 4096f)
                {
                    clipped++;
                }
            }

            //Measure the fraction of energy in the predicted DFT bin, excluding transitions.
            if(i >= 140 && (i - 140) % 100 < 40)
            {
                int tone = (i - 140) / 100;
                double step = 2 * Math.PI * (tone + 1) * 250 / 8000;
                double real = 0;
                double imag = 0;
                for(int k = 0; k < audio.length; k++)
                {
                    real += audio[k] * Math.cos(step * k);
                    imag += audio[k] * Math.sin(step * k);
                    energy[tone] += audio[k] * audio[k];
                }
                toneEnergy[tone] += 2 * (real * real + imag * imag) / audio.length;
            }
        }

        for(int i = 0; i < energy.length; i++)
        {
            assertTrue("Tone " + (i + 1) * 250 + " Hz", toneEnergy[i] > 0.85 * energy[i]);
        }
        assertTrue("Excessive clipping", clipped < frames.size() * 160 * 0.001);
    }
}
