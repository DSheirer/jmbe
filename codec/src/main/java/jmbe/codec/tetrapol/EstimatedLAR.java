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

/**
 * Estimated log area ratio reconstruction levels, in coefficient order. PAS 0001-7 section 5.5
 * describes the quantizers but omits their values. See docs/TETRAPOL.md for calibration details.
 */
final class EstimatedLAR
{
    private static final double[][] LEVELS = {
        {-1.4674, -1.3689, -1.2703, -1.1718, -1.1257, -1.0795, -1.0333, -0.9871,
         -0.9250, -0.8628, -0.8007, -0.7385, -0.6927, -0.6469, -0.6011, -0.5553,
         -0.4689, -0.3825, -0.3200, -0.2575, -0.1950, -0.1149, -0.0373, 0.0381,
         0.1137, 0.1905, 0.2647, 0.3407, 0.4214, 0.5125, 0.6297, 0.8154},
        {-0.3880, -0.2874, -0.2186, -0.1562, -0.1007, -0.0468, 0.0061, 0.0585,
         0.1106, 0.1629, 0.2152, 0.2652, 0.3144, 0.3623, 0.4097, 0.4583,
         0.5067, 0.5571, 0.6067, 0.6550, 0.7084, 0.7636, 0.8182, 0.8723,
         0.9263, 0.9768, 1.0279, 1.0789, 1.1322, 1.1899, 1.2734, 1.3703},
        {-0.8138, -0.6340, -0.5326, -0.4481, -0.3740, -0.3038, -0.2369, -0.1715,
         -0.1050, -0.0366, 0.0342, 0.1074, 0.1825, 0.2615, 0.3500, 0.4599},
        {-0.2392, -0.1236, -0.0321, 0.0505, 0.1267, 0.1959, 0.2577, 0.3183,
         0.3783, 0.4390, 0.5012, 0.5681, 0.6420, 0.7422, 0.8538, 0.9907},
        {-0.5539, -0.4355, -0.3463, -0.2733, -0.2092, -0.1504, -0.0944, -0.0396,
         0.0147, 0.0700, 0.1273, 0.1867, 0.2494, 0.3168, 0.3911, 0.4880},
        {-0.0769, 0.0722, 0.1832, 0.2797, 0.3751, 0.4790, 0.6052, 0.7896},
        {-0.3477, -0.2096, -0.1102, -0.0262, 0.0566, 0.1440, 0.2434, 0.3711},
        {-0.2215, -0.0925, 0.0127, 0.1066, 0.1965, 0.2844, 0.3849, 0.5281},
        {-0.4070, -0.2860, -0.1951, -0.1183, -0.0474, 0.0237, 0.1032, 0.2075},
        {-0.1801, -0.0642, 0.0197, 0.0920, 0.1606, 0.2300, 0.3055, 0.4049},
    };

    static double lookup(int coefficient, int index)
    {
        return LEVELS[coefficient][index];
    }
}
