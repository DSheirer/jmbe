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

package jmbe.edac;

/**
 * Speech traffic channel (TCH/S) coding tables for the TETRA ACELP and AMR 4.75 kbps codecs, transcribed from the
 * ETSI EN 300 395-2 V1.3.1 channel coding C code (arrays_TETRA.tab and arrays_AMR475.tab).  Bit positions are
 * 1-based, as in the reference code.
 */
final class TetraSpeechChannelTables
{
    private TetraSpeechChannelTables()
    {
    }

    /**
     * ACELP class 0 (unprotected) speech bit positions (1-based).
     */
    static final short[] TAB0_ACELP = {
        35, 36, 37, 38, 39, 40, 41, 42, 43, 47, 48, 56,
        61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 74, 75,
        83, 88, 89, 90, 91, 92, 93, 94, 95, 96, 97, 101,
        102, 110, 115, 116, 117, 118, 119, 120, 121, 122, 123, 124,
        128, 129, 137
    };

    /**
     * ACELP class 1 (rate 8/12) speech bit positions (1-based).
     */
    static final short[] TAB1_ACELP = {
        58, 85, 112, 54, 81, 108, 135, 50, 77, 104, 131, 45,
        72, 99, 126, 55, 82, 109, 136, 5, 13, 34, 8, 16,
        17, 22, 23, 24, 25, 26, 6, 14, 7, 15, 60, 87,
        114, 46, 73, 100, 127, 44, 71, 98, 125, 33, 49, 76,
        103, 130, 59, 86, 113, 57, 84, 111
    };

    /**
     * ACELP class 2 (rate 8/18, CRC protected) speech bit positions (1-based).
     */
    static final short[] TAB2_ACELP = {
        18, 19, 20, 21, 31, 32, 53, 80, 107, 134, 1, 2,
        3, 4, 9, 10, 11, 12, 27, 28, 29, 30, 52, 79,
        106, 133, 51, 78, 105, 132
    };

    /**
     * ACELP class 1 puncturing matrix.
     */
    static final short[] A1_ACELP = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 1, 0,
        1, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    /**
     * ACELP class 2 puncturing matrix.
     */
    static final short[] A2_ACELP = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 0, 0, 0, 1, 0, 0, 0
    };

    /**
     * ACELP class 1 puncturing matrix with frame stealing.
     */
    static final short[] FS_A1_ACELP = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 1, 0,
        1, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    /**
     * ACELP class 2 puncturing matrix with frame stealing.
     */
    static final short[] FS_A2_ACELP = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0
    };

    /**
     * ACELP CRC bit 1 coverage.
     */
    static final short[] TAB_CRC1_ACELP = {
        1, 5, 8, 9, 13, 15, 16, 17, 19, 21, 22, 24,
        25, 31, 32, 35, 36, 38, 40, 43, 44, 45, 48, 49,
        50, 51, 53, 54, 56
    };

    /**
     * ACELP CRC bit 2 coverage.
     */
    static final short[] TAB_CRC2_ACELP = {
        2, 6, 9, 10, 14, 16, 17, 18, 20, 22, 23, 25,
        26, 32, 33, 36, 37, 39, 41, 44, 45, 46, 49, 50,
        51, 52, 54, 55, 57
    };

    /**
     * ACELP CRC bit 3 coverage.
     */
    static final short[] TAB_CRC3_ACELP = {
        3, 7, 10, 11, 15, 17, 18, 19, 21, 23, 24, 26,
        27, 33, 34, 37, 38, 40, 42, 45, 46, 47, 50, 51,
        52, 53, 55, 56, 58
    };

    /**
     * ACELP CRC bit 4 coverage.
     */
    static final short[] TAB_CRC4_ACELP = {
        1, 4, 5, 9, 11, 12, 13, 15, 17, 18, 20, 21,
        27, 28, 31, 32, 34, 36, 39, 40, 41, 44, 45, 46,
        47, 49, 50, 52, 57, 59
    };

    /**
     * ACELP CRC bit 5 coverage.
     */
    static final short[] TAB_CRC5_ACELP = {
        2, 5, 6, 10, 12, 13, 14, 16, 18, 19, 21, 22,
        28, 29, 32, 33, 35, 37, 40, 41, 42, 45, 46, 47,
        48, 50, 51, 53, 58, 60
    };

    /**
     * ACELP CRC bit 6 coverage.
     */
    static final short[] TAB_CRC6_ACELP = {
        3, 6, 7, 11, 13, 14, 15, 17, 19, 20, 22, 23,
        29, 30, 33, 34, 36, 38, 41, 42, 43, 46, 47, 48,
        49, 51, 52, 54, 59
    };

    /**
     * ACELP CRC bit 7 coverage.
     */
    static final short[] TAB_CRC7_ACELP = {
        4, 7, 8, 12, 14, 15, 16, 18, 20, 21, 23, 24,
        30, 31, 34, 35, 37, 39, 42, 43, 44, 47, 48, 49,
        50, 52, 53, 55, 60
    };

    /**
     * ACELP CRC bit 8 coverage.
     */
    static final short[] TAB_CRC8_ACELP = {
        1, 2, 3, 4, 8, 13, 14, 16, 19, 20, 22, 23,
        25, 26, 27, 28, 29, 30, 32, 33, 34, 36, 37, 40,
        41, 42, 44, 48, 50, 53, 56, 57, 58, 59, 60
    };

    /**
     * ACELP CRC bit 1 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC1_ACELP = {
        1, 4, 5, 7, 9, 10, 11, 12, 16, 19, 20, 22,
        24, 25, 26, 27
    };

    /**
     * ACELP CRC bit 2 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC2_ACELP = {
        1, 2, 4, 6, 7, 8, 9, 13, 16, 17, 19, 21,
        22, 23, 24, 28
    };

    /**
     * ACELP CRC bit 3 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC3_ACELP = {
        2, 3, 5, 7, 8, 9, 10, 14, 17, 18, 20, 22,
        23, 24, 25, 29
    };

    /**
     * ACELP CRC bit 4 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC4_ACELP = {
        3, 4, 6, 8, 9, 10, 11, 15, 18, 19, 21, 23,
        24, 25, 26, 30
    };

    /**
     * AMR 4.75 class 0 speech bit positions (1-based).
     */
    static final short[] TAB0_AMR = {
        32, 33, 34, 35, 36, 37, 38, 41, 42, 43, 44, 53,
        54, 55, 56, 57, 58, 59, 60, 61, 65, 66, 67, 68,
        69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 85, 86,
        87, 88, 89, 90, 91, 92, 93, 94, 95
    };

    /**
     * AMR 4.75 class 0 speech bit positions for each frame with frame stealing.
     */
    static final short[][] FS_TAB0_AMR = {
        {
            19, 20, 21, 22, 23, 32, 33, 34, 35, 36, 37, 38,
            39, 40, 41, 42, 43, 44, 45, 53, 54, 55, 56, 57,
            58, 59, 60, 61, 65, 66, 67, 68, 69, 70, 71, 72,
            73, 74, 75, 76, 77, 78, 79, 85, 86, 87, 88, 89,
            90, 91, 92, 93, 94, 95
        },
        {
            19, 20, 21, 22, 23, 32, 33, 34, 35, 36, 37, 38,
            39, 40, 41, 42, 43, 44, 45, 53, 54, 55, 56, 57,
            58, 59, 60, 61
        }
    };

    /**
     * AMR 4.75 class 1 speech bit positions (1-based).
     */
    static final short[] TAB1_AMR = {
        49, 62, 63, 83, 30, 48, 47, 46, 64, 52, 18, 20,
        22, 45, 39, 40, 79, 23, 21, 19, 17, 31, 80, 81,
        82, 51, 84, 29, 24, 50
    };

    /**
     * AMR 4.75 class 1 speech bit positions for each frame with frame stealing.
     */
    static final short[][] FS_TAB1_AMR = {
        {
            28, 49, 62, 63, 83, 30, 48, 47, 46, 64, 52, 18,
            17, 31, 80, 81, 82, 51, 84, 29, 24, 50, 25
        },
        {
            28, 49, 30, 48, 47, 46, 52, 18, 17, 31, 51, 29,
            24, 50, 25
        }
    };

    /**
     * AMR 4.75 class 2 speech bit positions (1-based).
     */
    static final short[] TAB2_AMR = {
        25, 28, 27, 26, 16, 15, 14, 13, 12, 11, 10, 9,
        8, 7, 6, 5, 4, 3, 2, 1
    };

    /**
     * AMR 4.75 class 2 speech bit positions for each frame with frame stealing.
     */
    static final short[][] FS_TAB2_AMR = {
        {
            27, 26, 16, 15, 14, 13, 12, 11, 10, 9, 8, 7,
            6, 5, 4, 3, 2, 1
        },
        {
            27, 26, 16, 15, 14, 13, 12, 11, 10, 9, 8, 7,
            6, 5, 4, 3, 2, 1
        }
    };

    /**
     * AMR class 1 puncturing matrix.
     */
    static final short[] A1_AMR = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 1, 0,
        1, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    /**
     * AMR class 2 puncturing matrix.
     */
    static final short[] A2_AMR = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
        1, 1, 1, 1, 1, 0, 0, 0, 1, 0, 0, 0
    };

    /**
     * AMR class 1 puncturing matrix with frame stealing.
     */
    static final short[] FS_A1_AMR = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 0, 1, 0,
        1, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    /**
     * AMR class 2 puncturing matrix with frame stealing.
     */
    static final short[] FS_A2_AMR = {
        1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 0,
        1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0
    };

    /**
     * AMR class 0 bit count for each frame with frame stealing.
     */
    static final short[] FS_N0_AMR = {
        54, 28
    };

    /**
     * AMR class 1 bit count for each frame with frame stealing.
     */
    static final short[] FS_N1_AMR = {
        23, 15
    };

    /**
     * AMR class 2 bit count for each frame with frame stealing.
     */
    static final short[] FS_N2_AMR = {
        18, 18
    };

    /**
     * AMR speech bit positions that are set to fixed values for each frame with frame stealing.
     */
    static final short[][] FS_FIXED_BIT_TAB_AMR = {
        {

        },
        {
            62, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73,
            74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85,
            86, 87, 88, 89, 90, 91, 92, 93, 94, 95
        }
    };

    /**
     * AMR fixed bit values with frame stealing (LTP emphasised gain values).
     */
    static final short[] FS_FIXED_BIT_LIST_AMR = {
        1, 0, 0, 0, 0, 1, 0, 1, 0, 0, 1, 1,
        1, 1, 0, 1, 0, 0, 1, 1, 0, 1, 0, 0,
        0, 1, 1, 1, 0, 0, 1, 0, 0, 1
    };

    /**
     * AMR CRC bit 1 coverage.
     */
    static final short[] TAB_CRC1_AMR = {
        1, 5, 8, 9, 13, 15, 16, 17, 19, 21, 22, 24,
        25, 31, 32, 35, 36, 38, 40, 43, 44, 45, 48, 49,
        50, 51, 53, 54, 56
    };

    /**
     * AMR CRC bit 2 coverage.
     */
    static final short[] TAB_CRC2_AMR = {
        2, 6, 9, 10, 14, 16, 17, 18, 20, 22, 23, 25,
        26, 32, 33, 36, 37, 39, 41, 44, 45, 46, 49, 50,
        51, 52, 54, 55, 57
    };

    /**
     * AMR CRC bit 3 coverage.
     */
    static final short[] TAB_CRC3_AMR = {
        3, 7, 10, 11, 15, 17, 18, 19, 21, 23, 24, 26,
        27, 33, 34, 37, 38, 40, 42, 45, 46, 47, 50, 51,
        52, 53, 55, 56, 58
    };

    /**
     * AMR CRC bit 4 coverage.
     */
    static final short[] TAB_CRC4_AMR = {
        1, 4, 5, 9, 11, 12, 13, 15, 17, 18, 20, 21,
        27, 28, 31, 32, 34, 36, 39, 40, 41, 44, 45, 46,
        47, 49, 50, 52, 57, 59
    };

    /**
     * AMR CRC bit 5 coverage.
     */
    static final short[] TAB_CRC5_AMR = {
        2, 5, 6, 10, 12, 13, 14, 16, 18, 19, 21, 22,
        28, 29, 32, 33, 35, 37, 40, 41, 42, 45, 46, 47,
        48, 50, 51, 53, 58, 60
    };

    /**
     * AMR CRC bit 6 coverage.
     */
    static final short[] TAB_CRC6_AMR = {
        3, 6, 7, 11, 13, 14, 15, 17, 19, 20, 22, 23,
        29, 30, 33, 34, 36, 38, 41, 42, 43, 46, 47, 48,
        49, 51, 52, 54, 59
    };

    /**
     * AMR CRC bit 7 coverage.
     */
    static final short[] TAB_CRC7_AMR = {
        4, 7, 8, 12, 14, 15, 16, 18, 20, 21, 23, 24,
        30, 31, 34, 35, 37, 39, 42, 43, 44, 47, 48, 49,
        50, 52, 53, 55, 60
    };

    /**
     * AMR CRC bit 8 coverage.
     */
    static final short[] TAB_CRC8_AMR = {
        1, 2, 3, 4, 8, 13, 14, 16, 19, 20, 22, 23,
        25, 26, 27, 28, 29, 30, 32, 33, 34, 36, 37, 40,
        41, 42, 44, 48, 50, 53, 56, 57, 58, 59, 60
    };

    /**
     * AMR CRC bit 1 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC1_AMR = {
        1, 4, 5, 7, 9, 10, 11, 12, 16, 19, 20, 22,
        24, 25, 26, 27, 31, 34, 35
    };

    /**
     * AMR CRC bit 2 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC2_AMR = {
        1, 2, 4, 6, 7, 8, 9, 13, 16, 17, 19, 21,
        22, 23, 24, 28, 31, 32, 36
    };

    /**
     * AMR CRC bit 3 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC3_AMR = {
        2, 3, 5, 7, 8, 9, 10, 14, 17, 18, 20, 22,
        23, 24, 25, 29, 32, 33, 35
    };

    /**
     * AMR CRC bit 4 coverage with frame stealing.
     */
    static final short[] FS_TAB_CRC4_AMR = {
        3, 4, 6, 8, 9, 10, 11, 15, 18, 19, 21, 23,
        24, 25, 26, 30, 33, 34, 36
    };
}
