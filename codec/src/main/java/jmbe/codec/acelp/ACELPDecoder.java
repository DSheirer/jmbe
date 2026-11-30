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

import static jmbe.codec.acelp.TetraFixedPoint.add;
import static jmbe.codec.acelp.TetraFixedPoint.addSh;
import static jmbe.codec.acelp.TetraFixedPoint.extractH;
import static jmbe.codec.acelp.TetraFixedPoint.extractHi;
import static jmbe.codec.acelp.TetraFixedPoint.extractL;
import static jmbe.codec.acelp.TetraFixedPoint.extractLo;
import static jmbe.codec.acelp.TetraFixedPoint.lAdd;
import static jmbe.codec.acelp.TetraFixedPoint.lMac;
import static jmbe.codec.acelp.TetraFixedPoint.lMac0;
import static jmbe.codec.acelp.TetraFixedPoint.lMsu0;
import static jmbe.codec.acelp.TetraFixedPoint.lMult;
import static jmbe.codec.acelp.TetraFixedPoint.lMult0;
import static jmbe.codec.acelp.TetraFixedPoint.lNegate;
import static jmbe.codec.acelp.TetraFixedPoint.lShl;
import static jmbe.codec.acelp.TetraFixedPoint.lShr;
import static jmbe.codec.acelp.TetraFixedPoint.lShrR;
import static jmbe.codec.acelp.TetraFixedPoint.lSub;
import static jmbe.codec.acelp.TetraFixedPoint.loadSh;
import static jmbe.codec.acelp.TetraFixedPoint.loadSh16;
import static jmbe.codec.acelp.TetraFixedPoint.log2;
import static jmbe.codec.acelp.TetraFixedPoint.mpyMix;
import static jmbe.codec.acelp.TetraFixedPoint.mult;
import static jmbe.codec.acelp.TetraFixedPoint.normL;
import static jmbe.codec.acelp.TetraFixedPoint.pow2;
import static jmbe.codec.acelp.TetraFixedPoint.round;
import static jmbe.codec.acelp.TetraFixedPoint.shl;
import static jmbe.codec.acelp.TetraFixedPoint.shr;
import static jmbe.codec.acelp.TetraFixedPoint.storeHi;
import static jmbe.codec.acelp.TetraFixedPoint.sub;
import static jmbe.codec.acelp.TetraFixedPoint.subSh;
import static jmbe.codec.acelp.TetraFixedPoint.subSh16;

/**
 * TETRA ACELP 4567 bps speech decoder (ETSI EN 300 395-2 clause 4).  This is a bit exact transcription of the ETSI
 * reference decoder (sdec_tet.c and the decoder routines of sub_sc_d.c and sub_dsp.c).
 *
 * Each 30 ms speech frame of 137 bits decodes to 240 samples of 8 kHz 16-bit PCM audio.
 */
public class ACELPDecoder
{
    /**
     * Number of speech bits in a frame
     */
    public static final int FRAME_BITS = 137;

    /**
     * Number of audio samples produced for each frame (30 ms)
     */
    public static final int FRAME_SAMPLES = 240;

    private static final int L_FRAME = 240;
    private static final int L_SUBFR = 60;
    private static final int P = 10;
    private static final int PP1 = 11;
    private static final int PIT_MIN = 20;
    private static final int PIT_MAX = 143;
    private static final int L_INTER = 15;
    private static final int PARM_SIZE = 23;
    private static final int GAMMA3 = 24576;
    private static final int GAMMA4 = 27853;
    private static final int[] BITNO = {8, 9, 9, 8, 14, 1, 1, 6, 5, 14, 1, 1, 6, 5, 14, 1, 1, 6, 5, 14, 1, 1, 6};
    private static final int[] LSP_OLD_INIT = {30000, 26000, 21000, 15000, 8000, 0, -8000, -15000, -21000, -26000};
    private static final int[] INTER32_M1_3 = {-49, 66, -96, 142, -207, 294, -407, 553, -739, 981, -1304, 1758,
        -2452, 3688, -6669, 27072, 13496, -5287, 3179, -2182, 1587, -1185, 893, -672, 500, -366, 263, -183, 125, -84,
        59, -47};
    private static final int[] INTER32_1_3 = {-47, 59, -84, 125, -183, 263, -366, 500, -672, 893, -1185, 1587, -2182,
        3179, -5287, 13496, 27072, -6669, 3688, -2452, 1758, -1304, 981, -739, 553, -407, 294, -207, 142, -96, 66,
        -49};

    /**
     * Zero samples ahead of the excitation history.  The reference code can read one sample before its history
     * buffer for the largest fractional pitch lag, which is a zero here.
     */
    private static final int EXC_GUARD = 2;
    private static final int EXC = EXC_GUARD + PIT_MAX + L_INTER;
    private static final int F_OFFSET = 64;
    private static final int[] F_GAMMA3 = facPond(GAMMA3);
    private static final int[] F_GAMMA4 = facPond(GAMMA4);

    private final int[] mOldExc = new int[EXC + L_FRAME];
    private final int[] mLspOld = new int[P];
    private final int[] mLspNew = new int[P];
    private final int[] mMemSyn = new int[P];
    private final int[] mOldParm = new int[PARM_SIZE];
    private int mOldT0;
    private int mLastEnerCod;
    private int mLastEnerPit;

    //Work buffers
    private final int[] mParm = new int[PARM_SIZE + 1];
    private final int[] mAt = new int[PP1 * 4];
    private final int[] mAp3 = new int[PP1];
    private final int[] mAp4 = new int[PP1];
    private final int[] mZeroF = new int[L_SUBFR + F_OFFSET];
    private final int[] mCode = new int[L_SUBFR + 4];
    private final int[] mLsp = new int[P];
    private final int[] mSynTmp = new int[80];
    private final int[] mH = new int[L_SUBFR];
    private final int[] mF1 = new int[6];
    private final int[] mF2 = new int[6];
    private final int[] mLog = new int[2];

    /**
     * Constructs an instance
     */
    public ACELPDecoder()
    {
        reset();
    }

    /**
     * Resets the decoder to its initial state for a new call.
     */
    public void reset()
    {
        mOldT0 = 60;
        java.util.Arrays.fill(mOldParm, 0);
        mLastEnerCod = 0;
        mLastEnerPit = 0;
        java.util.Arrays.fill(mOldExc, 0);
        java.util.Arrays.fill(mMemSyn, 0);
        System.arraycopy(LSP_OLD_INIT, 0, mLspOld, 0, P);
        java.util.Arrays.fill(mLspNew, 0);
    }

    /**
     * Decodes a speech frame.
     *
     * @param bits array of 137 speech bits (0 or 1), ordered as in the ETSI serial stream
     * @param badFrame true if the frame is corrupt (bad frame indicator), causing the decoder to conceal the frame
     * @param synth array of at least 240 samples to receive the decoded 16-bit PCM audio
     */
    public void decode(int[] bits, boolean badFrame, int[] synth)
    {
        if(bits == null || bits.length < FRAME_BITS)
        {
            throw new IllegalArgumentException("ACELP frame requires " + FRAME_BITS + " bits");
        }

        //Bits2prm_Tetra
        mParm[0] = badFrame ? 1 : 0;
        int pointer = 0;

        for(int i = 0; i < PARM_SIZE; i++)
        {
            int value = 0;

            for(int j = 0; j < BITNO[i]; j++)
            {
                value = shl(value, 1);

                if(bits[pointer++] == 1)
                {
                    value += 1;
                }
            }

            mParm[i + 1] = value;
        }

        decodTetra(mParm, synth);

        //Post_Process
        for(int i = 0; i < L_FRAME; i++)
        {
            synth[i] = add(synth[i], synth[i]);
        }
    }

    /**
     * Decod_Tetra
     */
    private void decodTetra(int[] parm, int[] synth)
    {
        int bfi = parm[0];
        int p = 1;

        if(bfi == 0)
        {
            dLsp334(parm, p, mLspNew, mLspOld);
            System.arraycopy(parm, p, mOldParm, 0, PARM_SIZE);
        }
        else
        {
            System.arraycopy(mLspOld, 1, mLspNew, 1, P - 1);
            System.arraycopy(mOldParm, 0, parm, p, PARM_SIZE);
        }

        p += 3;

        intLpc4(mLspOld, mLspNew, mAt);
        System.arraycopy(mLspNew, 0, mLspOld, 0, P);

        int[] exc = mOldExc;
        int[] zeroF = mZeroF;
        int aOffset = 0;
        int t0 = 0;
        int t0Frac = 0;
        int t0Min = 0;

        for(int iSubfr = 0; iSubfr < L_FRAME; iSubfr += L_SUBFR)
        {
            int index = parm[p++];

            if(iSubfr == 0)
            {
                if(bfi == 0)
                {
                    if(index < 197)
                    {
                        int i = add(index, 2);
                        i = mult(i, 10923);
                        t0 = add(i, 19);
                        i = add(t0, add(t0, t0));
                        i = sub(58, i);
                        t0Frac = add(index, i);
                    }
                    else
                    {
                        t0 = sub(index, 112);
                        t0Frac = 0;
                    }
                }
                else
                {
                    t0 = mOldT0;
                    t0Frac = 0;
                }

                t0Min = sub(t0, 5);

                if(t0Min < PIT_MIN)
                {
                    t0Min = PIT_MIN;
                }

                int t0Max = add(t0Min, 9);

                if(t0Max > PIT_MAX)
                {
                    t0Max = PIT_MAX;
                    t0Min = sub(t0Max, 9);
                }
            }
            else
            {
                if(bfi == 0)
                {
                    int i = add(index, 2);
                    i = mult(i, 10923);
                    i = sub(i, 1);
                    t0 = add(t0Min, i);
                    i = add(i, add(i, i));
                    t0Frac = sub(index, add(i, 2));
                }
            }

            //Adaptive codebook vector
            predLt(exc, EXC + iSubfr, t0, t0Frac);

            //Noise filter F[]
            pondAi(mAt, aOffset, F_GAMMA3, mAp3);
            pondAi(mAt, aOffset, F_GAMMA4, mAp4);
            java.util.Arrays.fill(zeroF, 0);
            System.arraycopy(mAp3, 0, zeroF, F_OFFSET, PP1);
            synFilt(mAp4, 0, zeroF, F_OFFSET, zeroF, F_OFFSET, L_SUBFR, zeroF, F_OFFSET + PP1, false);

            for(int i = t0; i < L_SUBFR; i++)
            {
                int temp = mult(zeroF[F_OFFSET + i - t0], 26216);
                zeroF[F_OFFSET + i] = add(zeroF[F_OFFSET + i], temp);
            }

            index = parm[p++];
            int signCode = parm[p++];
            int shiftCode = parm[p++];
            dD4i60(index, signCode, shiftCode, zeroF, mCode);

            //Pitch and codebook gains
            index = parm[p++];
            int[] gains = decEner(index, bfi, mAt, aOffset, exc, EXC + iSubfr, mCode);
            int gainPit = gains[0];
            int gainCode = gains[1];

            for(int i = 0; i < L_SUBFR; i++)
            {
                int lTemp = lMult0(exc[EXC + i + iSubfr], gainPit);
                lTemp = lMac0(lTemp, mCode[i], gainCode);
                exc[EXC + i + iSubfr] = (short)lShrR(lTemp, 12);
            }

            synFilt(mAt, aOffset, exc, EXC + iSubfr, synth, iSubfr, L_SUBFR, mMemSyn, 0, true);
            aOffset += PP1;
        }

        //Shift the excitation history
        System.arraycopy(mOldExc, EXC_GUARD + L_FRAME, mOldExc, EXC_GUARD, PIT_MAX + L_INTER);
        mOldT0 = t0;
    }

    /**
     * Fac_Pond: computes the LPC spectral expansion factors gamma^i, i = 1 .. 10
     */
    private static int[] facPond(int gamma)
    {
        int[] fac = new int[P];
        fac[0] = gamma;

        for(int i = 1; i < P; i++)
        {
            fac[i] = round(lMult(fac[i - 1], gamma));
        }

        return fac;
    }

    /**
     * Pond_Ai: spectral expansion of the LPC coefficients
     */
    private static void pondAi(int[] a, int aOffset, int[] fac, int[] aExp)
    {
        aExp[0] = a[aOffset];

        for(int i = 1; i <= P; i++)
        {
            aExp[i] = round(lMult(a[aOffset + i], fac[i - 1]));
        }
    }

    /**
     * Syn_Filt: synthesis filter 1/A(z).  The memory is copied before filtering, so it may overlap the input or
     * output buffers.
     */
    private void synFilt(int[] a, int aOffset, int[] x, int xOffset, int[] y, int yOffset, int lg, int[] mem,
                         int memOffset, boolean update)
    {
        int[] tmp = mSynTmp;
        System.arraycopy(mem, memOffset, tmp, 0, P);

        for(int i = 0; i < lg; i++)
        {
            int s = loadSh(x[xOffset + i], 12);

            for(int j = 1; j <= P; j++)
            {
                s = lMsu0(s, a[aOffset + j], tmp[P + i - j]);
            }

            s = addSh(s, 1, 11);
            tmp[P + i] = extractH(lShl(s, 4));
        }

        System.arraycopy(tmp, P, y, yOffset, lg);

        if(update)
        {
            System.arraycopy(y, yOffset + lg - P, mem, memOffset, P);
        }
    }

    /**
     * Pred_Lt: adaptive codebook excitation with 1/3 resolution fractional pitch
     */
    private static void predLt(int[] exc, int offset, int t0, int frac)
    {
        if(frac == 0)
        {
            for(int i = 0; i < L_SUBFR; i++)
            {
                exc[offset + i] = exc[offset + i - t0];
            }
        }
        else if(frac == 1)
        {
            for(int i = 0; i < L_SUBFR; i++)
            {
                exc[offset + i] = inter32(exc, offset + i - t0 - 16, INTER32_1_3);
            }
        }
        else if(frac == -1)
        {
            for(int i = 0; i < L_SUBFR; i++)
            {
                exc[offset + i] = inter32(exc, offset + i - t0 - 15, INTER32_M1_3);
            }
        }
    }

    /**
     * Inter32_1_3 and Inter32_M1_3 interpolation filters
     */
    private static int inter32(int[] x, int start, int[] coef)
    {
        int s = 0;

        for(int i = 0; i < 32; i++)
        {
            s = lMac0(s, x[start + i], coef[i]);
        }

        s = lAdd(s, s);
        return round(s);
    }

    /**
     * D_D4i60: decodes the algebraic codebook vector, filtered by the noise filter F[]
     */
    private static void dD4i60(int index, int sign, int shift, int[] f, int[] cod)
    {
        int pos0 = shl(index & 31, 1);
        int pos1 = add(shr(index & 224, 2), 2);
        int pos2 = add(shr(index & 1792, 5), 4);
        int pos3 = add(shr(index & 14336, 8), 6);

        int base = F_OFFSET - shift;
        int p0 = base - pos0;
        int p1 = base - pos1;
        int p2 = base - pos2;
        int p3 = base - pos3;

        for(int i = 0; i < L_SUBFR; i++)
        {
            int lTmp = lMult0(f[p0 + i], 2896);
            lTmp = subSh(lTmp, f[p1 + i], 11);
            lTmp = addSh(lTmp, f[p2 + i], 11);
            lTmp = subSh(lTmp, f[p3 + i], 11);

            if(sign != 0)
            {
                lTmp = lNegate(lTmp);
            }

            cod[i] = storeHi(lTmp, 5);
        }
    }

    /**
     * D_Lsp334: decodes the split VQ LSP parameters
     */
    private static void dLsp334(int[] indice, int offset, int[] lsp, int[] lspOld)
    {
        int p = indice[offset] * 3;
        lsp[0] = ACELPTables.DICO1_CLSP[p];
        lsp[1] = ACELPTables.DICO1_CLSP[p + 1];
        lsp[2] = ACELPTables.DICO1_CLSP[p + 2];

        p = indice[offset + 1] * 3;
        lsp[3] = ACELPTables.DICO2_CLSP[p];
        lsp[4] = ACELPTables.DICO2_CLSP[p + 1];
        lsp[5] = ACELPTables.DICO2_CLSP[p + 2];

        p = indice[offset + 2] * 4;
        lsp[6] = ACELPTables.DICO3_CLSP[p];
        lsp[7] = ACELPTables.DICO3_CLSP[p + 1];
        lsp[8] = ACELPTables.DICO3_CLSP[p + 2];
        lsp[9] = ACELPTables.DICO3_CLSP[p + 3];

        //Minimum distance between lsp[2] and lsp[3]
        int temp = add(sub(917, lsp[2]), lsp[3]);

        if(temp > 0)
        {
            temp = shr(temp, 1);
            lsp[2] = add(lsp[2], temp);
            lsp[3] = sub(lsp[3], temp);
        }

        //Minimum distance between lsp[5] and lsp[6]
        temp = add(sub(1245, lsp[5]), lsp[6]);

        if(temp > 0)
        {
            temp = shr(temp, 1);
            lsp[5] = add(lsp[5], temp);
            lsp[6] = sub(lsp[6], temp);
        }

        //If the lsp[] aren't in order, keep the old lsp[]
        boolean outOfOrder = false;

        for(int i = 0; i < 9; i++)
        {
            if(sub(lsp[i], lsp[i + 1]) <= 0)
            {
                outOfOrder = true;
            }
        }

        if(outOfOrder)
        {
            System.arraycopy(lspOld, 0, lsp, 0, P);
        }
    }

    /**
     * Int_Lpc4: interpolates the LSPs and converts them to LPC parameters for the 4 subframes
     */
    private void intLpc4(int[] lspOld, int[] lspNew, int[] a)
    {
        int facNew = 8192;
        int facOld = 24576;

        for(int j = 0; j < 33; j += 11)
        {
            for(int i = 0; i < P; i++)
            {
                int t0 = lMult(lspOld[i], facOld);
                t0 = lMac(t0, lspNew[i], facNew);
                mLsp[i] = extractH(t0);
            }

            lspAz(mLsp, a, j);
            facOld = sub(facOld, 8192);
            facNew = add(facNew, 8192);
        }

        lspAz(lspNew, a, 33);
    }

    /**
     * Lsp_Az: converts LSPs to LPC coefficients
     */
    private void lspAz(int[] lsp, int[] a, int aOffset)
    {
        int[] f1 = mF1;
        int[] f2 = mF2;
        getLspPol(lsp, 0, f1);
        getLspPol(lsp, 1, f2);

        for(int i = 5; i > 0; i--)
        {
            f1[i] = lAdd(f1[i], f1[i - 1]);
            f2[i] = lSub(f2[i], f2[i - 1]);
        }

        a[aOffset] = 4096;

        for(int i = 1, j = 10; i <= 5; i++, j--)
        {
            int t0 = lAdd(f1[i], f2[i]);
            a[aOffset + i] = extractL(lShrR(t0, 13));
            t0 = lSub(f1[i], f2[i]);
            a[aOffset + j] = extractL(lShrR(t0, 13));
        }
    }

    /**
     * Get_Lsp_Pol: polynomial F1(z) or F2(z) coefficients from the even or odd LSPs, in Q24
     *
     * @param lsp array
     * @param lspOffset 0 for the even LSPs or 1 for the odd LSPs
     * @param f receives the 6 coefficients
     */
    private static void getLspPol(int[] lsp, int lspOffset, int[] f)
    {
        f[0] = loadSh(4096, 12);
        f[1] = subSh(0, lsp[lspOffset], 10);
        int l = lspOffset + 2;
        int fi = 2;

        for(int i = 2; i <= 5; i++)
        {
            f[fi] = f[fi - 2];

            for(int j = 1; j < i; j++, fi--)
            {
                int hi = extractHi(f[fi - 1]);
                int lo = extractLo(f[fi - 1], hi);
                int t0 = mpyMix(hi, lo, lsp[l]);
                t0 = lShl(t0, 1);
                f[fi] = lAdd(f[fi], f[fi - 2]);
                f[fi] = lSub(f[fi], t0);
            }

            f[fi] = subSh(f[fi], lsp[l], 10);
            fi += i;
            l += 2;
        }
    }

    /**
     * Lpc_Gain: energy of the impulse response of 1/A(z) for 60 samples
     */
    private int lpcGain(int[] a, int aOffset)
    {
        int[] h = mH;
        java.util.Arrays.fill(h, 0);
        h[0] = 1024;
        synFilt(a, aOffset, h, 0, h, 0, L_SUBFR, h, 1, false);

        int ener = 0;

        for(int i = 0; i < L_SUBFR; i++)
        {
            ener = lMac0(ener, h[i], h[i]);
        }

        return ener;
    }

    /**
     * Dec_Ener: decodes the pitch and codebook gains
     *
     * @return pitch gain (Q12) at index 0 and code gain (Q0) at index 1
     */
    private int[] decEner(int index, int bfi, int[] a, int aOffset, int[] prdLt, int prdLtOffset, int[] code)
    {
        int[] log = mLog;

        //Energy of impulse response of 1/A(z)
        int lTmp = lpcGain(a, aOffset);
        int expLpc = normL(lTmp);
        int enerLpc = extractH(lShl(lTmp, expLpc));

        //Energy of the adaptive codebook
        lTmp = 1;

        for(int i = 0; i < L_SUBFR; i++)
        {
            lTmp = lMac0(lTmp, prdLt[prdLtOffset + i], prdLt[prdLtOffset + i]);
        }

        int expPlt = normL(lTmp);
        int enerPlt = extractH(lShl(lTmp, expPlt));

        lTmp = lMult0(enerPlt, enerLpc);
        expPlt = add(expPlt, expLpc);
        log2(lTmp, log);
        lTmp = loadSh16(log[0]);
        lTmp = addSh(lTmp, log[1], 1);
        lTmp = subSh16(lTmp, expPlt);
        lTmp = addSh(lTmp, 1710, 8);
        lTmp = lShr(lTmp, 8);
        enerPlt = extractL(lTmp);

        //Energy from the code
        lTmp = 0;

        for(int i = 0; i < L_SUBFR; i++)
        {
            lTmp = lMac0(lTmp, code[i], code[i]);
        }

        int enerC = extractH(lTmp);
        lTmp = lMult0(enerC, enerLpc);
        log2(lTmp, log);
        lTmp = loadSh16(log[0]);
        lTmp = addSh(lTmp, log[1], 1);
        lTmp = subSh16(lTmp, expLpc);
        lTmp = subSh(lTmp, 4434, 8);
        lTmp = lShr(lTmp, 8);
        enerC = extractL(lTmp);

        if(bfi != 0)
        {
            mLastEnerPit = sub(mLastEnerPit, 128);

            if(mLastEnerPit < 0)
            {
                mLastEnerPit = 0;
            }

            mLastEnerCod = sub(mLastEnerCod, 128);

            if(mLastEnerCod < 0)
            {
                mLastEnerCod = 0;
            }
        }
        else
        {
            //Prediction on pitch energy
            lTmp = loadSh(mLastEnerPit, 8);
            lTmp = addSh(lTmp, mLastEnerCod, 7);
            lTmp = subSh(lTmp, 768, 9);

            if(lTmp < 0)
            {
                lTmp = 0;
            }

            int predPit = storeHi(lTmp, 7);

            //Prediction on code energy
            lTmp = loadSh(mLastEnerCod, 8);
            lTmp = addSh(lTmp, mLastEnerPit, 7);
            lTmp = subSh(lTmp, 768, 9);

            if(lTmp < 0)
            {
                lTmp = 0;
            }

            int predCod = storeHi(lTmp, 7);

            int j = shl(index, 1);
            mLastEnerPit = add(ACELPTables.T_QUA_ENER[j], predPit);
            mLastEnerCod = add(ACELPTables.T_QUA_ENER[j + 1], predCod);

            if(sub(mLastEnerPit, 6912) > 0)
            {
                mLastEnerPit = 6912;
            }

            if(sub(mLastEnerCod, 6400) > 0)
            {
                mLastEnerCod = 6400;
            }
        }

        //Quantized pitch gain
        lTmp = loadSh(mLastEnerPit, 6);
        lTmp = subSh(lTmp, enerPlt, 6);
        lTmp = addSh(lTmp, 12, 15);
        int exp = extractHi(lTmp);
        int frac = extractLo(lTmp, exp);
        lTmp = pow2(exp, frac);

        if(lSub(lTmp, 4915) > 0)
        {
            lTmp = 4915;
        }

        int gainPit = extractL(lTmp);

        //Innovative code gain
        lTmp = loadSh(mLastEnerCod, 6);
        lTmp = subSh(lTmp, enerC, 6);
        exp = extractHi(lTmp);
        frac = extractLo(lTmp, exp);
        lTmp = pow2(exp, frac);
        int gainCode = extractL(lTmp);

        log[0] = gainPit;
        log[1] = gainCode;
        return log;
    }
}
