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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import jmbe.JMBEAudioLibraryV3;
import jmbe.iface.IAudioCodecV3;

/** Offline listening check for a single clear call. See docs/TETRAPOL.md. */
public class DecodeTetrapol
{
    public static void main(String[] args) throws IOException
    {
        if(args.length != 3)
        {
            throw new IllegalArgumentException("Usage: DecodeTetrapol.java bits|packed|kit-hex input output.wav");
        }

        IAudioCodecV3 codec = new JMBEAudioLibraryV3().getAudioConverterV3("TETRAPOL");
        Path input = Path.of(args[1]);
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        switch(args[0])
        {
            case "packed" ->
            {
                try(var stream = Files.newInputStream(input))
                {
                    byte[] data = new byte[15];
                    int count;
                    while((count = stream.readNBytes(data, 0, data.length)) > 0)
                    {
                        if(count != data.length)
                        {
                            throw new IOException("Truncated final frame");
                        }
                        append(pcm, codec.getAudio(data));
                    }
                }
            }
            case "bits", "kit-hex" ->
            {
                try(var reader = Files.newBufferedReader(input))
                {
                    String line;
                    while((line = reader.readLine()) != null)
                    {
                        byte[] frame = args[0].equals("bits") ? parseBits(line) : parseKitHex(line);
                        append(pcm, codec.getAudio(frame));
                    }
                }
            }
            default -> throw new IllegalArgumentException("Expected bits, packed or kit-hex");
        }

        if(pcm.size() == 0)
        {
            throw new IOException("No speech frames");
        }
        AudioFormat format = new AudioFormat(8000, 16, 1, true, false);
        try(var audio = new AudioInputStream(new ByteArrayInputStream(pcm.toByteArray()), format, pcm.size() / 2);
            var out = Files.newOutputStream(Path.of(args[2]), java.nio.file.StandardOpenOption.CREATE_NEW))
        {
            AudioSystem.write(audio, AudioFileFormat.Type.WAVE, out);
        }
        System.out.printf("%d frames, %.2f seconds%n", pcm.size() / 320, pcm.size() / 16000.0);
    }

    private static byte[] parseBits(String line)
    {
        if(!line.matches("[01]{20}_?[01]{100}"))
        {
            throw new IllegalArgumentException("Expected 20 protected and 100 unprotected speech bits");
        }
        String bits = line.replace("_", "");
        byte[] bytes = new byte[15];
        for(int j = 0; j < bytes.length; j++)
        {
            bytes[j] = (byte)Integer.parseInt(bits.substring(j * 8, j * 8 + 8), 2);
        }
        return bytes;
    }

    private static byte[] parseKitHex(String line)
    {
        byte[] data = HexFormat.of().parseHex(line);
        for(int j = 0; j < data.length; j++)
        {
            data[j] = (byte)(Integer.reverse(data[j]) >>> 24);
        }
        return data;
    }

    private static void append(ByteArrayOutputStream pcm, float[] samples)
    {
        for(float sample: samples)
        {
            int value = Math.round(sample * 32768);
            pcm.write(value);
            pcm.write(value >> 8);
        }
    }
}
