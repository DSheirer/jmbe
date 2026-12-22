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

import jmbe.codec.FrameType;
import jmbe.codec.ambe.tone.ToneParameters;

/**
 * AMBE voice or tone frame that can be synthesized by the AMBE synthesizer.
 */
public interface IAMBEFrame
{
    /**
     * Frame type for this frame
     */
    FrameType getFrameType();

    /**
     * Indicates if this is a tone frame
     */
    boolean isToneFrame();

    /**
     * Model parameters for non-TONE frames.
     *
     * @param previous non-TONE voice parameters.
     * @return voice model parameters
     */
    AMBEModelParameters getVoiceParameters(AMBEModelParameters previous);

    /**
     * Tone parameters for TONE frames.
     *
     * @throws IllegalStateException if this is not a TONE frame type
     */
    ToneParameters getToneParameters();
}
