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

package jmbe.codec.amr;

/**
 * Fixed point basic operators used by the AMR speech decoder.  This is a transcription of the ITU-T/3GPP basic
 * operators (basicop2.c, oper_32b.c, log2.c, pow2.c, inv_sqrt.c and sqrt_l.c of 3GPP TS 26.073).
 *
 * Word16 values are carried in a Java int holding a value in the range -32768 to 32767 and Word32 values are
 * carried in a Java int.  The global overflow flag isn't modelled here: the decoder only reads it after the
 * synthesis filter, which tracks overflow itself.
 */
final class AMRFixedPoint
{
    static final int MAX_16 = 0x7FFF;
    static final int MIN_16 = -0x8000;
    static final int MAX_32 = 0x7FFFFFFF;
    static final int MIN_32 = 0x80000000;

    private AMRFixedPoint()
    {
    }

    static int saturate(int value)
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
        return saturate(var1 + var2);
    }

    static int sub(int var1, int var2)
    {
        return saturate(var1 - var2);
    }

    static int absS(int var1)
    {
        if(var1 == MIN_16)
        {
            return MAX_16;
        }

        return var1 < 0 ? -var1 : var1;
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

    static int lDepositH(int var1)
    {
        return var1 << 16;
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

    static int lMac(int lVar3, int var1, int var2)
    {
        return lAdd(lVar3, lMult(var1, var2));
    }

    static int lMsu(int lVar3, int var1, int var2)
    {
        return lSub(lVar3, lMult(var1, var2));
    }

    static int lShl(int lVar1, int var2)
    {
        if(var2 <= 0)
        {
            return lShr(lVar1, -Math.max(var2, -32));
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
            return lShl(lVar1, -Math.max(var2, -32));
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

        return saturate(product);
    }

    static int round(int lVar1)
    {
        return extractH(lAdd(lVar1, 0x00008000));
    }

    static int shl(int var1, int var2)
    {
        if(var2 < 0)
        {
            return shr(var1, -Math.max(var2, -16));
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
            return shl(var1, -Math.max(var2, -16));
        }

        if(var2 >= 15)
        {
            return var1 < 0 ? -1 : 0;
        }

        return var1 >> var2;
    }

    static int shrR(int var1, int var2)
    {
        if(var2 > 15)
        {
            return 0;
        }

        int out = shr(var1, var2);

        if(var2 > 0 && (var1 & (1 << (var2 - 1))) != 0)
        {
            out++;
        }

        return out;
    }

    static int normS(int var1)
    {
        if(var1 == 0)
        {
            return 0;
        }

        if(var1 == -1)
        {
            return 15;
        }

        if(var1 < 0)
        {
            var1 = ~var1;
        }

        int out = 0;

        while(var1 < 0x4000)
        {
            var1 <<= 1;
            out++;
        }

        return out;
    }

    static int normL(int lVar1)
    {
        if(lVar1 == 0)
        {
            return 0;
        }

        if(lVar1 == -1)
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

    /**
     * Fractional division var1 / var2 for 0 <= var1 <= var2.  The reference code aborts on invalid arguments, which
     * this version replaces with a saturated result so that corrupt input can't stop the decoder.
     */
    static int divS(int var1, int var2)
    {
        if(var1 <= 0 || var2 <= 0)
        {
            return 0;
        }

        if(var1 >= var2)
        {
            return MAX_16;
        }

        int out = 0;
        int num = var1;

        for(int iteration = 0; iteration < 15; iteration++)
        {
            out <<= 1;
            num <<= 1;

            if(num >= var2)
            {
                num = lSub(num, var2);
                out = add(out, 1);
            }
        }

        return out;
    }

    /**
     * High part of the double precision format of a 32-bit value (L_Extract).
     */
    static int extractHi(int l32)
    {
        return extractH(l32);
    }

    /**
     * Low part of the double precision format of a 32-bit value (L_Extract).
     *
     * @param l32 value
     * @param hi part from extractHi(l32)
     */
    static int extractLo(int l32, int hi)
    {
        return extractL(lMsu(lShr(l32, 1), hi, 16384));
    }

    /**
     * L_Comp: composes a 32-bit value from its double precision parts.
     */
    static int lComp(int hi, int lo)
    {
        return lMac(lDepositH(hi), lo, 1);
    }

    /**
     * Mpy_32_16: multiplies a double precision value by a 16-bit value.
     */
    static int mpy3216(int hi, int lo, int n)
    {
        return lMac(lMult(hi, n), mult(lo, n), 1);
    }

    /**
     * Log2_norm: base 2 logarithm of a normalized value.
     *
     * @param lx normalized value
     * @param exp normalization shift that was applied to lx
     * @param result with the integer exponent at index 0 and the Q15 fraction at index 1
     */
    static void log2Norm(int lx, int exp, int[] result)
    {
        if(lx <= 0)
        {
            result[0] = 0;
            result[1] = 0;
            return;
        }

        result[0] = sub(30, exp);
        lx = lShr(lx, 9);
        int i = extractH(lx);
        lx = lShr(lx, 1);
        int a = extractL(lx) & 0x7FFF;
        i = sub(i, 32);
        int ly = lMsu(lDepositH(AMRTables.LOG2_TABLE[i]),
            sub(AMRTables.LOG2_TABLE[i], AMRTables.LOG2_TABLE[i + 1]), a);
        result[1] = extractH(ly);
    }

    /**
     * Log2: base 2 logarithm of a positive value.
     *
     * @param result with the integer exponent at index 0 and the Q15 fraction at index 1
     */
    static void log2(int lx, int[] result)
    {
        int exp = normL(lx);
        log2Norm(lShl(lx, exp), exp, result);
    }

    /**
     * Pow2: power of 2 of the exponent and Q15 fraction.
     */
    static int pow2(int exponent, int fraction)
    {
        int lx = lMult(fraction, 32);
        int i = extractH(lx);
        lx = lShr(lx, 1);
        int a = extractL(lx) & 0x7FFF;
        lx = lMsu(lDepositH(AMRTables.POW2_TABLE[i]), sub(AMRTables.POW2_TABLE[i], AMRTables.POW2_TABLE[i + 1]), a);
        return lShrR(lx, sub(30, exponent));
    }

    /**
     * Inv_sqrt: 1/sqrt(lx)
     */
    static int invSqrt(int lx)
    {
        if(lx <= 0)
        {
            return 0x3FFFFFFF;
        }

        int exp = normL(lx);
        lx = lShl(lx, exp);
        exp = sub(30, exp);

        if((exp & 1) == 0)
        {
            lx = lShr(lx, 1);
        }

        exp = add(shr(exp, 1), 1);
        lx = lShr(lx, 9);
        int i = extractH(lx);
        lx = lShr(lx, 1);
        int a = extractL(lx) & 0x7FFF;
        i = sub(i, 16);
        int ly = lMsu(lDepositH(AMRTables.INV_SQRT_TABLE[i]),
            sub(AMRTables.INV_SQRT_TABLE[i], AMRTables.INV_SQRT_TABLE[i + 1]), a);
        return lShr(ly, exp);
    }

    /**
     * sqrt_l_exp: square root with exponent.
     *
     * @param lx value
     * @param exp receives the exponent at index 0
     * @return square root mantissa
     */
    static int sqrtLExp(int lx, int[] exp)
    {
        if(lx <= 0)
        {
            exp[0] = 0;
            return 0;
        }

        int e = normL(lx) & 0xFFFE;
        lx = lShl(lx, e);
        exp[0] = e;
        lx = lShr(lx, 9);
        int i = extractH(lx);
        lx = lShr(lx, 1);
        int a = extractL(lx) & 0x7FFF;
        i = sub(i, 16);
        return lMsu(lDepositH(AMRTables.SQRT_TABLE[i]), sub(AMRTables.SQRT_TABLE[i], AMRTables.SQRT_TABLE[i + 1]),
            a);
    }

    /**
     * gmed_n: median of n (odd, at most 9) values.
     */
    static int gmedN(int[] ind, int offset, int n)
    {
        int[] tmp = new int[9];
        int[] tmp2 = new int[9];
        System.arraycopy(ind, offset, tmp2, 0, n);
        int ix = 0;

        for(int i = 0; i < n; i++)
        {
            int max = -32767;

            for(int j = 0; j < n; j++)
            {
                if(sub(tmp2[j], max) >= 0)
                {
                    max = tmp2[j];
                    ix = j;
                }
            }

            tmp2[ix] = -32768;
            tmp[i] = ix;
        }

        return ind[offset + tmp[shr(n, 1)]];
    }
}
