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

/**
 * Fixed point basic operators used by the TETRA ACELP speech decoder.  This is a transcription of the ETSI
 * EN 300 395-2 bit exact operators (tetra_op.c, fbas_tet.c, fexp_tet.c and fmat_tet.c) that the decoder uses.
 *
 * Word16 values are carried in a Java int holding a value in the range -32768 to 32767 and Word32 values are
 * carried in a Java int.  The overflow flag isn't modelled because the decoder never reads it.
 */
final class TetraFixedPoint
{
    static final int MAX_16 = 0x7FFF;
    static final int MIN_16 = -0x8000;
    static final int MAX_32 = 0x7FFFFFFF;
    static final int MIN_32 = 0x80000000;

    /**
     * POW2[i] = -(2^i), used by the add_sh/sub_sh family of operators.
     */
    private static final int[] POW2 = {-1, -2, -4, -8, -16, -32, -64, -128, -256, -512, -1024, -2048, -4096, -8192,
        -16384, -32768};

    private TetraFixedPoint()
    {
    }

    /**
     * Limits the 32-bit value to the 16-bit range.
     */
    static int sature(int value)
    {
        if(value > MAX_16)
        {
            return MAX_16;
        }

        if(value < MIN_16)
        {
            return MIN_16;
        }

        return value;
    }

    static int add(int var1, int var2)
    {
        return sature(var1 + var2);
    }

    static int sub(int var1, int var2)
    {
        return sature(var1 - var2);
    }

    static int negate(int var1)
    {
        return var1 == MIN_16 ? MAX_16 : -var1;
    }

    static int extractH(int lVar1)
    {
        return (short)(lVar1 >> 16);
    }

    static int extractL(int lVar1)
    {
        return (short)lVar1;
    }

    static int lAdd(int lVar1, int lVar2)
    {
        int out = lVar1 + lVar2;

        if(((lVar1 ^ lVar2) & MIN_32) == 0 && ((out ^ lVar1) & MIN_32) != 0)
        {
            out = lVar1 < 0 ? MIN_32 : MAX_32;
        }

        return out;
    }

    static int lSub(int lVar1, int lVar2)
    {
        int out = lVar1 - lVar2;

        if(((lVar1 ^ lVar2) & MIN_32) != 0 && ((out ^ lVar1) & MIN_32) != 0)
        {
            out = lVar1 < 0 ? MIN_32 : MAX_32;
        }

        return out;
    }

    static int lMult(int var1, int var2)
    {
        int out = var1 * var2;
        return out != 0x40000000 ? out * 2 : MAX_32;
    }

    static int lMult0(int var1, int var2)
    {
        return var1 * var2;
    }

    static int lMac(int lVar3, int var1, int var2)
    {
        return lAdd(lVar3, lMult(var1, var2));
    }

    static int lMac0(int lVar3, int var1, int var2)
    {
        return lAdd(lVar3, lMult0(var1, var2));
    }

    static int lMsu(int lVar3, int var1, int var2)
    {
        return lSub(lVar3, lMult(var1, var2));
    }

    static int lMsu0(int lVar3, int var1, int var2)
    {
        return lSub(lVar3, lMult0(var1, var2));
    }

    static int lNegate(int lVar1)
    {
        return lVar1 == MIN_32 ? MAX_32 : -lVar1;
    }

    static int lShl(int lVar1, int var2)
    {
        if(var2 <= 0)
        {
            return lShr(lVar1, -var2);
        }

        for(; var2 > 0; var2--)
        {
            if(lVar1 > 0x3FFFFFFF)
            {
                return MAX_32;
            }

            if(lVar1 < 0xC0000000)
            {
                return MIN_32;
            }

            lVar1 *= 2;
        }

        return lVar1;
    }

    static int lShr(int lVar1, int var2)
    {
        if(var2 < 0)
        {
            return lShl(lVar1, -var2);
        }

        if(var2 >= 31)
        {
            return lVar1 < 0 ? -1 : 0;
        }

        return lVar1 >> var2;
    }

    static int lShrR(int lVar1, int var2)
    {
        if(var2 > 31)
        {
            return 0;
        }

        int out = lShr(lVar1, var2);

        if(var2 > 0 && (lVar1 & (1 << (var2 - 1))) != 0)
        {
            out++;
        }

        return out;
    }

    static int mult(int var1, int var2)
    {
        int product = ((var1 * var2) & 0xFFFF8000) >> 15;

        if((product & 0x00010000) != 0)
        {
            product |= 0xFFFF0000;
        }

        return sature(product);
    }

    static int normL(int lVar1)
    {
        if(lVar1 == 0)
        {
            return 0;
        }

        if(lVar1 == 0xFFFFFFFF)
        {
            return 31;
        }

        if(lVar1 < 0)
        {
            lVar1 = ~lVar1;
        }

        int out = 0;

        while(lVar1 < 0x40000000)
        {
            lVar1 <<= 1;
            out++;
        }

        return out;
    }

    static int round(int lVar1)
    {
        return extractH(lAdd(lVar1, 0x00008000));
    }

    static int shl(int var1, int var2)
    {
        if(var2 < 0)
        {
            return shr(var1, -var2);
        }

        if(var2 > 15)
        {
            return var1 == 0 ? 0 : (var1 > 0 ? MAX_16 : MIN_16);
        }

        int result = var1 << var2;

        if(result != (short)result)
        {
            return var1 > 0 ? MAX_16 : MIN_16;
        }

        return result;
    }

    static int shr(int var1, int var2)
    {
        if(var2 < 0)
        {
            return shl(var1, -var2);
        }

        if(var2 >= 15)
        {
            return var1 < 0 ? -1 : 0;
        }

        return var1 >> var2;
    }

    /**
     * L_var2 + (var1 << shift), computed as L_var2 - var1 * -(2^shift).
     */
    static int addSh(int lVar2, int var1, int shift)
    {
        return lMsu0(lVar2, var1, POW2[shift]);
    }

    /**
     * L_var2 + (var1 << 16)
     */
    static int addSh16(int lVar2, int var1)
    {
        return lMsu(lVar2, var1, MIN_16);
    }

    /**
     * L_var2 - (var1 << shift)
     */
    static int subSh(int lVar2, int var1, int shift)
    {
        return lMac0(lVar2, var1, POW2[shift]);
    }

    /**
     * L_var2 - (var1 << 16)
     */
    static int subSh16(int lVar2, int var1)
    {
        return lMac(lVar2, var1, MIN_16);
    }

    /**
     * var1 << shift as a 32-bit value
     */
    static int loadSh(int var1, int shift)
    {
        return lMsu0(0, var1, POW2[shift]);
    }

    /**
     * var1 << 16 as a 32-bit value
     */
    static int loadSh16(int var1)
    {
        return lMsu(0, var1, MIN_16);
    }

    /**
     * Extracts 16 bits from the 32-bit value after shifting it right by (16 - var2).
     */
    static int storeHi(int lVar1, int var2)
    {
        return extractL(lShr(lVar1, 16 - var2));
    }

    /**
     * High part of the double precision format of a 32-bit value (L_extract).
     */
    static int extractHi(int l32)
    {
        return extractH(lShl(l32, 1));
    }

    /**
     * Low part of the double precision format of a 32-bit value (L_extract).
     *
     * @param l32 value
     * @param hi part from extractHi(l32)
     */
    static int extractLo(int l32, int hi)
    {
        return extractL(subSh(l32, hi, 15));
    }

    /**
     * Multiplies a double precision value by a 16-bit value.
     */
    static int mpyMix(int hi1, int lo1, int lo2)
    {
        int p1 = extractH(lMult0(lo1, lo2));
        return addSh(lMult0(hi1, lo2), p1, 1);
    }

    /**
     * Base 2 logarithm of a positive 32-bit value.
     *
     * @param lx value
     * @param result with the integer exponent at index 0 and the Q15 fraction at index 1
     */
    static void log2(int lx, int[] result)
    {
        if(lx <= 0)
        {
            result[0] = 0;
            result[1] = 0;
            return;
        }

        int exp = normL(lx);
        lx = lShl(lx, exp);
        result[0] = sub(30, exp);
        lx = lShr(lx, 9);
        int i = extractH(lx);
        lx = lShr(lx, 1);
        int a = extractL(lx) & 0x7FFF;
        i = sub(i, 32);
        int ly = lMsu(ACELPTables.TAB_LOG2[i] << 16, sub(ACELPTables.TAB_LOG2[i], ACELPTables.TAB_LOG2[i + 1]), a);
        result[1] = extractH(ly);
    }

    /**
     * Power of 2 of the exponent and Q15 fraction.
     */
    static int pow2(int exponent, int fraction)
    {
        int lx = lShl(fraction, 6);
        int i = extractH(lx);
        lx = lShr(lx, 1);
        int a = extractL(lx) & 0x7FFF;
        lx = lMsu(ACELPTables.TAB_POW2[i] << 16, sub(ACELPTables.TAB_POW2[i], ACELPTables.TAB_POW2[i + 1]), a);
        return lShrR(lx, sub(30, exponent));
    }
}
