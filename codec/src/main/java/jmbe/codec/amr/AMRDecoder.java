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

import java.util.Arrays;

import static jmbe.codec.amr.AMRFixedPoint.MAX_32;
import static jmbe.codec.amr.AMRFixedPoint.absS;
import static jmbe.codec.amr.AMRFixedPoint.add;
import static jmbe.codec.amr.AMRFixedPoint.divS;
import static jmbe.codec.amr.AMRFixedPoint.extractH;
import static jmbe.codec.amr.AMRFixedPoint.extractHi;
import static jmbe.codec.amr.AMRFixedPoint.extractL;
import static jmbe.codec.amr.AMRFixedPoint.extractLo;
import static jmbe.codec.amr.AMRFixedPoint.gmedN;
import static jmbe.codec.amr.AMRFixedPoint.invSqrt;
import static jmbe.codec.amr.AMRFixedPoint.lAdd;
import static jmbe.codec.amr.AMRFixedPoint.lDepositH;
import static jmbe.codec.amr.AMRFixedPoint.lMac;
import static jmbe.codec.amr.AMRFixedPoint.lMsu;
import static jmbe.codec.amr.AMRFixedPoint.lMult;
import static jmbe.codec.amr.AMRFixedPoint.lShl;
import static jmbe.codec.amr.AMRFixedPoint.lShr;
import static jmbe.codec.amr.AMRFixedPoint.lShrR;
import static jmbe.codec.amr.AMRFixedPoint.lSub;
import static jmbe.codec.amr.AMRFixedPoint.log2;
import static jmbe.codec.amr.AMRFixedPoint.log2Norm;
import static jmbe.codec.amr.AMRFixedPoint.mpy3216;
import static jmbe.codec.amr.AMRFixedPoint.mult;
import static jmbe.codec.amr.AMRFixedPoint.negate;
import static jmbe.codec.amr.AMRFixedPoint.normL;
import static jmbe.codec.amr.AMRFixedPoint.normS;
import static jmbe.codec.amr.AMRFixedPoint.pow2;
import static jmbe.codec.amr.AMRFixedPoint.round;
import static jmbe.codec.amr.AMRFixedPoint.shl;
import static jmbe.codec.amr.AMRFixedPoint.shr;
import static jmbe.codec.amr.AMRFixedPoint.shrR;
import static jmbe.codec.amr.AMRFixedPoint.sqrtLExp;
import static jmbe.codec.amr.AMRFixedPoint.sub;

/**
 * AMR 4.75 kbps (MR475) speech decoder.  This is a bit exact transcription of the 3GPP TS 26.073 fixed point
 * reference decoder (Speech_Decode_Frame and Decoder_amr with their post filter and post processing), limited to
 * the MR475 mode.
 *
 * The decoder accepts good and bad speech frames only.  Discontinuous transmission (SID and NO_DATA frames) isn't
 * supported, so the reference DTX state machine never leaves its speech state and is omitted.  Decoder homing
 * frames reset the decoder as in the reference decoder program.
 *
 * Each 20 ms speech frame of 95 bits decodes to 160 samples of 8 kHz 16-bit PCM audio.
 */
public class AMRDecoder
{
    /**
     * Number of speech bits in an AMR 4.75 kbps frame
     */
    public static final int FRAME_BITS = 95;

    /**
     * Number of audio samples produced for each frame (20 ms)
     */
    public static final int FRAME_SAMPLES = 160;

    private static final int L_FRAME = 160;
    private static final int L_SUBFR = 40;
    private static final int M = 10;
    private static final int MP1 = 11;
    private static final int PIT_MIN = 20;
    private static final int PIT_MAX = 143;
    private static final int L_INTERPOL = 11;
    private static final int LSF_GAP = 205;
    private static final int SHARPMAX = 13017;
    private static final int MU = 26214;
    private static final int AGC_FAC = 29491;
    private static final int EHF_MASK = 0x0008;
    private static final int PRMNO = 17;
    private static final int PRMNO_FIRST_SUBFRAME = 7;
    private static final int ALPHA = 29491;
    private static final int ONE_ALPHA = 3277;
    private static final int L_CBGAINHIST = 7;
    private static final int L_ENERGYHIST = 60;
    private static final int FRAMEENERGYLIMIT = 17578;
    private static final int LOWERNOISELIMIT = 20;
    private static final int UPPERNOISELIMIT = 1953;
    private static final int EXPCONST = 5243;
    private static final int PHDGAINMEMSIZE = 5;
    private static final int PHDTHR1LTP = 9830;
    private static final int PHDTHR2LTP = 14746;
    private static final int ONFACTPLUS1 = 16384;
    private static final int ONLENGTH = 2;
    private static final int L_H = 22;
    private static final int NPRED = 4;
    private static final int MIN_ENERGY = -14336;
    private static final int MIN_ENERGY_MR122 = -2381;
    private static final int[] PRED = {5571, 4751, 2785, 1556};
    private static final int[] CDOWN = {32767, 32112, 32112, 32112, 32112, 32112, 22937};
    private static final int[] PDOWN = {32767, 32112, 32112, 26214, 9830, 6553, 6553};
    private static final int[] GAMMA3 = {18022, 9912, 5451, 2998, 1649, 907, 499, 274, 151, 83};
    private static final int[] GAMMA4 = {22938, 16057, 11240, 7868, 5508, 3856, 2699, 1889, 1322, 925};
    private static final int[] HP_B = {7699, -15398, 7699};
    private static final int[] HP_A = {8192, 15836, -7667};
    private static final int UP_SAMP_MAX = 6;
    private static final int L_INTER10 = L_INTERPOL - 1;
    private static final int[] INTER_6 = {29443, 28346, 25207, 20449, 14701, 8693, 3143, -1352, -4402, -5865, -5850,
        -4673, -2783, -672, 1211, 2536, 3130, 2991, 2259, 1170, 0, -1001, -1652, -1868, -1666, -1147, -464, 218, 756,
        1060, 1099, 904, 550, 135, -245, -514, -634, -602, -451, -231, 0, 191, 308, 340, 296, 198, 78, -36, -120, -163,
        -165, -132, -79, -19, 34, 73, 91, 89, 70, 38, 0};

    /**
     * Offset of the current subframe excitation exc[0] within the excitation history buffer.
     */
    private static final int EXC = PIT_MAX + L_INTERPOL;

    private static final int SPEECH = 0;
    private static final int DTX = 1;
    private static final int DTX_MUTE = 2;
    private static final int DTX_MAX_EMPTY_THRESH = 50;
    private static final int DTX_LOG_EN_ADJUST_MR475 = -1023;
    private static final int PN_INITIAL_SEED = 0x70816958;
    private static final int CN_PULSES = 10;

    //Decoder_amr state
    private final int[] mOldExc = new int[L_SUBFR + PIT_MAX + L_INTERPOL];
    private final int[] mLspOld = new int[M];
    private final int[] mMemSyn = new int[M];
    private int mSharp;
    private int mOldT0;
    private int mPrevBf;
    private int mState;
    private final int[] mExcEnergyHist = new int[9];
    private int mT0LagBuff;
    private int mInBackgroundNoise;
    private int mVoicedHangover;
    private final int[] mLtpGainHistory = new int[9];

    //D_plsf state
    private final int[] mPastRq = new int[M];
    private final int[] mPastLsfQ = new int[M];

    //ec_gain_pitch and ec_gain_code state
    private final int[] mPbuf = new int[5];
    private int mPastGainPit;
    private int mPrevGp;
    private final int[] mGbuf = new int[5];
    private int mPastGainCode;
    private int mPrevGc;

    //gc_pred state
    private final int[] mPastQuaEn = new int[NPRED];
    private final int[] mPastQuaEnMR122 = new int[NPRED];

    //Cb_gain_average state
    private final int[] mCbGainHistory = new int[L_CBGAINHIST];
    private int mHangVar;
    private int mHangCount;

    //lsp_avg state
    private final int[] mLspMeanSave = new int[M];

    //Bgn_scd state
    private final int[] mFrameEnergyHist = new int[L_ENERGYHIST];
    private int mBgHangover;

    //ph_disp state
    private final int[] mGainMem = new int[PHDGAINMEMSIZE];
    private int mPhPrevState;
    private int mPhPrevCbGain;
    private boolean mPhLockFull;
    private int mPhOnset;

    //Post_Filter state
    private final int[] mMemSynPst = new int[M];
    private final int[] mRes2 = new int[L_SUBFR];
    private final int[] mSynthBuf = new int[L_FRAME + M];
    private int mAgcPastGain;
    private int mPreemphMem;

    //Post_Process state
    private int mY2Hi;
    private int mY2Lo;
    private int mY1Hi;
    private int mY1Lo;
    private int mX0;
    private int mX1;

    //dtx_dec state.  Without SID frames the decoder is only in a DTX state when frames are bad from the start of
    //the call (or from a reset) up to the first good frame.
    private int mDtxGlobalState;
    private int mSinceLastSid;
    private int mTrueSidPeriodInv;
    private int mLogEn;
    private int mOldLogEn;
    private int mPnSeedRx;
    private final int[] mDtxLsp = new int[M];
    private final int[] mDtxLspOld = new int[M];
    private int mLogPgMean;
    private int mLogEnAdjust;

    //Decoder homing
    private boolean mResetFlag;
    private boolean mResetFlagOld = true;

    //Work buffers
    private final int[] mParm = new int[PRMNO];
    private final int[] mAt = new int[4 * MP1];
    private final int[] mLspNew = new int[M];
    private final int[] mPrevLsf = new int[M];
    private final int[] mLsfI = new int[M];
    private final int[] mCode = new int[L_SUBFR];
    private final int[] mExcp = new int[L_SUBFR];
    private final int[] mExcEnhanced = new int[L_SUBFR];
    private final int[] mLsp = new int[M];
    private final int[] mLsf1Q = new int[M];
    private final int[] mF1 = new int[6];
    private final int[] mF2 = new int[6];
    private final int[] mSynTmp = new int[80];
    private final int[] mInnoSav = new int[L_SUBFR];
    private final int[] mPsPoss = new int[L_SUBFR];
    private final int[] mAp3 = new int[MP1];
    private final int[] mAp4 = new int[MP1];
    private final int[] mH = new int[L_H];
    private final int[] mTmp = new int[M];
    private final int[] mPair = new int[2];
    private int mT0;
    private int mT0Frac;
    private int mGainPit;
    private int mGainCode;

    /**
     * Constructs an instance
     */
    public AMRDecoder()
    {
        reset();
    }

    /**
     * Resets the decoder to its initial state for a new call.
     */
    public void reset()
    {
        speechDecodeFrameReset();
        mResetFlag = false;
        mResetFlagOld = true;
    }

    /**
     * Speech_Decode_Frame_reset
     */
    private void speechDecodeFrameReset()
    {
        decoderAmrReset(false);

        //Post_Filter_reset
        Arrays.fill(mMemSynPst, 0);
        Arrays.fill(mRes2, 0);
        Arrays.fill(mSynthBuf, 0);
        mAgcPastGain = 4096;
        mPreemphMem = 0;

        //Post_Process_reset
        mY2Hi = 0;
        mY2Lo = 0;
        mY1Hi = 0;
        mY1Lo = 0;
        mX0 = 0;
        mX1 = 0;
    }

    /**
     * Decoder_amr_reset.  A reset for DTX (mode MRDTX) keeps the synthesis filter memory, the previous LSPs, the
     * excitation energy history, the LSP average, the gain predictor and the DTX state.
     */
    private void decoderAmrReset(boolean dtx)
    {
        Arrays.fill(mOldExc, 0);

        if(!dtx)
        {
            Arrays.fill(mMemSyn, 0);
            copy(AMRTables.LSP_INIT_DATA, mLspOld);
            Arrays.fill(mExcEnergyHist, 0);
            copy(AMRTables.MEAN_LSF_5, mLspMeanSave);
            Arrays.fill(mPastQuaEn, MIN_ENERGY);
            Arrays.fill(mPastQuaEnMR122, MIN_ENERGY_MR122);

            //dtx_dec_reset
            mSinceLastSid = 0;
            mTrueSidPeriodInv = 1 << 13;
            mLogEn = 3500;
            mOldLogEn = 3500;
            mPnSeedRx = PN_INITIAL_SEED;
            copy(AMRTables.LSP_INIT_DATA, mDtxLsp);
            copy(AMRTables.LSP_INIT_DATA, mDtxLspOld);
            mLogPgMean = 0;
            mLogEnAdjust = 0;
            mDtxGlobalState = DTX;
        }

        mSharp = 0;
        mOldT0 = 40;
        mPrevBf = 0;
        mState = 0;
        mT0LagBuff = 40;
        mInBackgroundNoise = 0;
        mVoicedHangover = 0;
        Arrays.fill(mLtpGainHistory, 0);
        Arrays.fill(mCbGainHistory, 0);
        mHangVar = 0;
        mHangCount = 0;
        Arrays.fill(mPastRq, 0);
        copy(AMRTables.MEAN_LSF_5, mPastLsfQ);
        Arrays.fill(mPbuf, 1640);
        mPastGainPit = 0;
        mPrevGp = 16384;
        Arrays.fill(mGbuf, 1);
        mPastGainCode = 0;
        mPrevGc = 1;
        Arrays.fill(mFrameEnergyHist, 0);
        mBgHangover = 0;
        Arrays.fill(mGainMem, 0);
        mPhPrevState = 0;
        mPhPrevCbGain = 0;
        mPhLockFull = false;
        mPhOnset = 0;
    }

    private static void copy(short[] source, int[] destination)
    {
        for(int i = 0; i < destination.length; i++)
        {
            destination[i] = source[i];
        }
    }

    /**
     * Decodes an AMR 4.75 kbps speech frame.
     *
     * @param bits array of 95 speech bits (0 or 1) in the 3GPP TS 26.073 parameter order (not the TS 26.101
     * sensitivity ordering)
     * @param badFrame true if the frame is corrupt (RX_SPEECH_BAD), causing the decoder to conceal the frame
     * @param synth array of at least 160 samples to receive the decoded 16-bit PCM audio
     */
    public void decode(int[] bits, boolean badFrame, int[] synth)
    {
        if(bits == null || bits.length < FRAME_BITS)
        {
            throw new IllegalArgumentException("AMR 4.75 frame requires " + FRAME_BITS + " bits");
        }

        bits2prm(bits, mParm);

        if(mResetFlagOld)
        {
            mResetFlag = isHomingFrame(mParm, PRMNO_FIRST_SUBFRAME);
        }

        if(mResetFlag && mResetFlagOld)
        {
            Arrays.fill(synth, 0, L_FRAME, EHF_MASK);
        }
        else
        {
            speechDecodeFrame(mParm, badFrame, synth);
        }

        if(!mResetFlagOld)
        {
            mResetFlag = isHomingFrame(mParm, PRMNO);
        }

        if(mResetFlag)
        {
            speechDecodeFrameReset();
        }

        mResetFlagOld = mResetFlag;
    }

    /**
     * Bits2prm for MR475
     */
    private static void bits2prm(int[] bits, int[] prm)
    {
        int pointer = 0;

        for(int i = 0; i < PRMNO; i++)
        {
            int value = 0;

            for(int j = 0; j < AMRTables.BITNO_MR475[i]; j++)
            {
                value = shl(value, 1);

                if(bits[pointer++] == 1)
                {
                    value = add(value, 1);
                }
            }

            prm[i] = value;
        }
    }

    /**
     * Decoder homing frame test against the first parameterCount parameters.
     */
    private static boolean isHomingFrame(int[] prm, int parameterCount)
    {
        for(int i = 0; i < parameterCount; i++)
        {
            if(prm[i] != AMRTables.DHF_MR475[i])
            {
                return false;
            }
        }

        return true;
    }

    /**
     * Speech_Decode_Frame
     */
    private void speechDecodeFrame(int[] parm, boolean badFrame, int[] synth)
    {
        decoderAmr(parm, badFrame ? 1 : 0, synth, mAt);
        postFilter(synth, mAt);
        postProcess(synth);

        for(int i = 0; i < L_FRAME; i++)
        {
            synth[i] = (short)(synth[i] & 0xFFF8);
        }
    }

    /**
     * Decoder_amr for the MR475 mode with good (bfi = 0) or bad (bfi = 1) speech frames.
     */
    private void decoderAmr(int[] parm, int bfi, int[] synth, int[] aT)
    {
        int[] exc = mOldExc;
        int[] code = mCode;
        int[] excp = mExcp;
        int[] excEnhanced = mExcEnhanced;
        int indexMr475 = 0;
        final int pdfi = 0;
        final int prevPdf = 0;

        int newDtxState = rxDtxHandler(bfi);

        if(newDtxState != SPEECH)
        {
            decoderAmrReset(true);
            dtxDec(newDtxState, synth, aT);
            lsfLsp(mPastLsfQ, mLspOld);
            lspAvg(mPastLsfQ);
            mDtxGlobalState = newDtxState;
            return;
        }

        if(bfi != 0)
        {
            mState = add(mState, 1);
        }
        else if(sub(mState, 6) == 0)
        {
            mState = 5;
        }
        else
        {
            mState = 0;
        }

        if(sub(mState, 6) > 0)
        {
            mState = 6;
        }

        if(mDtxGlobalState == DTX)
        {
            mState = 5;
            mPrevBf = 0;
        }
        else if(mDtxGlobalState == DTX_MUTE)
        {
            mState = 5;
            mPrevBf = 1;
        }

        System.arraycopy(mPastLsfQ, 0, mPrevLsf, 0, M);

        dPlsf3(bfi, parm, 0, mLspNew);
        int p = 3;
        intLpc1to3(mLspOld, mLspNew, aT);
        System.arraycopy(mLspNew, 0, mLspOld, 0, M);

        int az = 0;
        int evenSubfr = 0;
        int subfrNr = -1;

        for(int iSubfr = 0; iSubfr < L_FRAME; iSubfr += L_SUBFR)
        {
            subfrNr = add(subfrNr, 1);
            evenSubfr = sub(1, evenSubfr);
            int pitFlag = iSubfr;

            //Pitch lag
            int index = parm[p++];
            int t0Min = sub(mOldT0, 5);

            if(sub(t0Min, PIT_MIN) < 0)
            {
                t0Min = PIT_MIN;
            }

            int t0Max = add(t0Min, 9);

            if(sub(t0Max, PIT_MAX) > 0)
            {
                t0Max = PIT_MAX;
                t0Min = sub(t0Max, 9);
            }

            decLag3(index, t0Min, t0Max, pitFlag, mOldT0);
            int t0 = mT0;
            int t0Frac = mT0Frac;
            mT0LagBuff = t0;

            if(bfi != 0)
            {
                if(sub(mOldT0, PIT_MAX) < 0)
                {
                    mOldT0 = add(mOldT0, 1);
                }

                t0 = mOldT0;
                t0Frac = 0;

                if(mInBackgroundNoise != 0 && sub(mVoicedHangover, 4) > 0)
                {
                    t0 = mT0LagBuff;
                }
            }

            predLt3or6(exc, EXC, t0, t0Frac);

            //Algebraic codebook
            index = parm[p++];
            int sign = parm[p++];
            decode2i40x9bits(subfrNr, sign, index, code);
            int pitSharp = shl(mSharp, 1);

            for(int i = t0; i < L_SUBFR; i++)
            {
                int temp = mult(code[i - t0], pitSharp);
                code[i] = add(code[i], temp);
            }

            //Gains
            if(evenSubfr != 0)
            {
                indexMr475 = parm[p++];
            }

            if(bfi == 0)
            {
                decGain(indexMr475, code, evenSubfr);
            }
            else
            {
                mGainPit = ecGainPitch(mState);
                mGainCode = ecGainCode(mState);
            }

            mGainPit = ecGainPitchUpdate(bfi, mPrevBf, mGainPit);
            mGainCode = ecGainCodeUpdate(bfi, mPrevBf, mGainCode);
            int gainPit = mGainPit;
            int gainCode = mGainCode;

            pitSharp = gainPit;

            if(sub(pitSharp, SHARPMAX) > 0)
            {
                pitSharp = SHARPMAX;
            }

            if(evenSubfr == 0)
            {
                mSharp = gainPit;

                if(sub(mSharp, SHARPMAX) > 0)
                {
                    mSharp = SHARPMAX;
                }
            }

            pitSharp = shl(pitSharp, 1);

            if(sub(pitSharp, 16384) > 0)
            {
                for(int i = 0; i < L_SUBFR; i++)
                {
                    int temp = mult(exc[EXC + i], pitSharp);
                    int lTemp = lMult(temp, gainPit);
                    excp[i] = round(lTemp);
                }
            }

            if(bfi == 0)
            {
                System.arraycopy(mLtpGainHistory, 1, mLtpGainHistory, 0, 8);
                mLtpGainHistory[8] = gainPit;
            }

            if((mPrevBf != 0 || bfi != 0) && mInBackgroundNoise != 0)
            {
                if(sub(gainPit, 12288) > 0)
                {
                    gainPit = add(shr(sub(gainPit, 12288), 1), 12288);
                }

                if(sub(gainPit, 14745) > 0)
                {
                    gainPit = 14745;
                }
            }

            intLsf(mPrevLsf, mPastLsfQ, iSubfr, mLsfI);
            int gainCodeMix = cbGainAverage(gainCode, mLsfI, mLspMeanSave, bfi, mPrevBf, pdfi, prevPdf,
                mInBackgroundNoise, mVoicedHangover);

            int pitchFac = gainPit;
            int tmpShift = 1;

            for(int i = 0; i < L_SUBFR; i++)
            {
                excEnhanced[i] = exc[EXC + i];
                int lTemp = lMult(exc[EXC + i], pitchFac);
                lTemp = lMac(lTemp, code[i], gainCode);
                lTemp = lShl(lTemp, tmpShift);
                exc[EXC + i] = round(lTemp);
            }

            mPhLockFull = false;

            if(sub(mVoicedHangover, 3) > 0 && mInBackgroundNoise != 0 && bfi != 0)
            {
                mPhLockFull = true;
            }

            phDisp(excEnhanced, gainCodeMix, gainPit, code, pitchFac, tmpShift);

            int lTemp = 0;

            for(int i = 0; i < L_SUBFR; i++)
            {
                lTemp = lMac(lTemp, excEnhanced[i], excEnhanced[i]);
            }

            lTemp = lShr(lTemp, 1);
            lTemp = sqrtLExp(lTemp, mPair);
            int temp = mPair[0];
            lTemp = lShr(lTemp, add(shr(temp, 1), 15));
            lTemp = lShr(lTemp, 2);
            int excEnergy = extractL(lTemp);

            if(sub(mVoicedHangover, 5) > 0 && mInBackgroundNoise != 0 && sub(mState, 4) < 0 &&
                ((pdfi != 0 && prevPdf != 0) || bfi != 0 || mPrevBf != 0))
            {
                boolean carefulFlag = pdfi != 0 && bfi == 0;
                exCtrl(excEnhanced, excEnergy, mExcEnergyHist, mVoicedHangover, mPrevBf, carefulFlag);
            }

            if(!(mInBackgroundNoise != 0 && (bfi != 0 || mPrevBf != 0) && sub(mState, 4) < 0))
            {
                System.arraycopy(mExcEnergyHist, 1, mExcEnergyHist, 0, 8);
                mExcEnergyHist[8] = excEnergy;
            }

            boolean overflow;

            if(sub(pitSharp, 16384) > 0)
            {
                for(int i = 0; i < L_SUBFR; i++)
                {
                    excp[i] = add(excp[i], excEnhanced[i]);
                }

                agc2(excEnhanced, excp, L_SUBFR);
                overflow = synFilt(aT, az, excp, 0, synth, iSubfr, L_SUBFR, mMemSyn, 0, false);
            }
            else
            {
                overflow = synFilt(aT, az, excEnhanced, 0, synth, iSubfr, L_SUBFR, mMemSyn, 0, false);
            }

            if(overflow)
            {
                for(int i = 0; i < mOldExc.length; i++)
                {
                    mOldExc[i] = shr(mOldExc[i], 2);
                }

                for(int i = 0; i < L_SUBFR; i++)
                {
                    excEnhanced[i] = shr(excEnhanced[i], 2);
                }

                synFilt(aT, az, excEnhanced, 0, synth, iSubfr, L_SUBFR, mMemSyn, 0, true);
            }
            else
            {
                System.arraycopy(synth, iSubfr + L_SUBFR - M, mMemSyn, 0, M);
            }

            System.arraycopy(mOldExc, L_SUBFR, mOldExc, 0, PIT_MAX + L_INTERPOL);
            az += MP1;
            mOldT0 = t0;
        }

        mInBackgroundNoise = bgnScd(mLtpGainHistory, synth);
        mPrevBf = bfi;
        lspAvg(mPastLsfQ);
        mDtxGlobalState = newDtxState;
    }

    /**
     * rx_dtx_handler for good and bad speech frames.  Bad frames keep the decoder in the DTX state when it is
     * already in a DTX state, which only happens at the start of a call since there are no SID frames.
     *
     * @return new DTX state
     */
    private int rxDtxHandler(int bfi)
    {
        if((mDtxGlobalState == DTX || mDtxGlobalState == DTX_MUTE) && bfi != 0)
        {
            mSinceLastSid = add(mSinceLastSid, 1);
            return sub(mSinceLastSid, DTX_MAX_EMPTY_THRESH) > 0 ? DTX_MUTE : DTX;
        }

        mSinceLastSid = 0;
        return SPEECH;
    }

    /**
     * dtx_dec: comfort noise generation without SID updates.  The LSF history mean stays at zero without SID frames,
     * so the LSF variability term is always zero.
     */
    private void dtxDec(int newState, int[] synth, int[] aT)
    {
        int[] lspInt = mLsp;
        int[] lsfInt = mLsf1Q;

        mLogEnAdjust = add(mult(mLogEnAdjust, 29491), shr(mult(shl(DTX_LOG_EN_ADJUST_MR475, 5), 3277), 5));

        int intFac = shl(add(1, mSinceLastSid), 10);
        intFac = mult(intFac, mTrueSidPeriodInv);

        if(sub(intFac, 1024) > 0)
        {
            intFac = 1024;
        }

        intFac = shl(intFac, 4);
        int lLogEnInt = lMult(intFac, mLogEn);

        for(int i = 0; i < M; i++)
        {
            lspInt[i] = mult(intFac, mDtxLsp[i]);
        }

        intFac = sub(16384, intFac);
        lLogEnInt = lMac(lLogEnInt, intFac, mOldLogEn);

        for(int i = 0; i < M; i++)
        {
            lspInt[i] = add(lspInt[i], mult(intFac, mDtxLspOld[i]));
            lspInt[i] = shl(lspInt[i], 1);
        }

        //Advance the pseudo noise generator for the (zero) LSF variability index
        pseudonoise(3);

        lspLsf(lspInt, lsfInt);
        reorderLsf(lsfInt);
        System.arraycopy(lsfInt, 0, mPastLsfQ, 0, M);
        lsfLsp(lsfInt, lspInt);
        lspAz(lspInt, aT, 0);
        System.arraycopy(aT, 0, aT, MP1, MP1);
        System.arraycopy(aT, 0, aT, 2 * MP1, MP1);
        System.arraycopy(aT, 0, aT, 3 * MP1, MP1);

        int[] refl = mTmp;
        aRefl(aT, 1, refl);
        int predErr = AMRFixedPoint.MAX_16;

        for(int i = 0; i < M; i++)
        {
            predErr = mult(predErr, sub(AMRFixedPoint.MAX_16, mult(refl[i], refl[i])));
        }

        log2(predErr, mPair);
        int logPg = shl(sub(mPair[0], 15), 12);
        logPg = shr(sub(0, add(logPg, shr(mPair[1], 15 - 12))), 1);
        mLogPgMean = add(mult(29491, mLogPgMean), mult(3277, logPg));

        lLogEnInt = lShr(lLogEnInt, 10);
        lLogEnInt = lAdd(lLogEnInt, 4 * 65536);
        lLogEnInt = lSub(lLogEnInt, lShl(logPg, 4));
        lLogEnInt = lAdd(lLogEnInt, lShl(mLogEnAdjust, 5));
        int logEnIntE = extractH(lLogEnInt);
        int logEnIntM = extractL(lShr(lSub(lLogEnInt, lDepositH(logEnIntE)), 1));
        int level = extractL(pow2(logEnIntE, logEnIntM));

        int[] ex = mCode;

        for(int i = 0; i < 4; i++)
        {
            buildCnCode(ex);

            for(int j = 0; j < L_SUBFR; j++)
            {
                ex[j] = mult(level, ex[j]);
            }

            synFilt(aT, 0, ex, 0, synth, i * L_SUBFR, L_SUBFR, mMemSyn, 0, true);
        }

        mHangVar = 20;
        mHangCount = 0;

        if(newState == DTX_MUTE)
        {
            int tmpIntLength = mSinceLastSid;

            if(sub(tmpIntLength, 32) > 0)
            {
                tmpIntLength = 32;
            }

            if(tmpIntLength <= 0)
            {
                tmpIntLength = 8;
            }

            mTrueSidPeriodInv = divS(1 << 10, shl(tmpIntLength, 10));
            mSinceLastSid = 0;
            System.arraycopy(mDtxLsp, 0, mDtxLspOld, 0, M);
            mOldLogEn = mLogEn;
            mLogEn = sub(mLogEn, 256);
        }
    }

    /**
     * pseudonoise: pseudo random bit generator
     */
    private int pseudonoise(int noBits)
    {
        int noiseBits = 0;

        for(int i = 0; i < noBits; i++)
        {
            int sn = mPnSeedRx & 1;

            if((mPnSeedRx & 0x10000000) != 0)
            {
                sn ^= 1;
            }

            noiseBits = shl(noiseBits, 1);
            noiseBits = noiseBits | (extractL(mPnSeedRx) & 1);
            mPnSeedRx = lShr(mPnSeedRx, 1);

            if((sn & 1) != 0)
            {
                mPnSeedRx = mPnSeedRx | 0x40000000;
            }
        }

        return noiseBits;
    }

    /**
     * build_CN_code: random comfort noise excitation
     */
    private void buildCnCode(int[] cod)
    {
        Arrays.fill(cod, 0, L_SUBFR, 0);

        for(int k = 0; k < CN_PULSES; k++)
        {
            int i = pseudonoise(2);
            i = shr(extractL(lMult(i, 10)), 1);
            i = add(i, k);
            int j = pseudonoise(1);
            cod[i] = j > 0 ? 4096 : -4096;
        }
    }

    /**
     * A_Refl: converts the LP coefficients a[1..M] to reflection coefficients
     */
    private static void aRefl(int[] a, int aOffset, int[] refl)
    {
        int[] aState = new int[M];
        int[] bState = new int[M];
        System.arraycopy(a, aOffset, aState, 0, M);

        for(int i = M - 1; i >= 0; i--)
        {
            if(sub(absS(aState[i]), 4096) >= 0)
            {
                Arrays.fill(refl, 0, M, 0);
                return;
            }

            refl[i] = shl(aState[i], 3);
            int lTemp = lMult(refl[i], refl[i]);
            int lAcc = lSub(MAX_32, lTemp);
            int normShift = normL(lAcc);
            int scale = sub(15, normShift);
            lAcc = lShl(lAcc, normShift);
            int normProd = round(lAcc);
            int mult = divS(16384, normProd);

            for(int j = 0; j < i; j++)
            {
                lAcc = lDepositH(aState[j]);
                lAcc = lMsu(lAcc, refl[i], aState[i - j - 1]);
                int temp = round(lAcc);
                lTemp = lMult(mult, temp);
                lTemp = lShrR(lTemp, scale);

                int abs = lTemp == AMRFixedPoint.MIN_32 ? MAX_32 : Math.abs(lTemp);

                if(lSub(abs, 32767) > 0)
                {
                    Arrays.fill(refl, 0, M, 0);
                    return;
                }

                bState[j] = extractL(lTemp);
            }

            System.arraycopy(bState, 0, aState, 0, i);
        }
    }

    /**
     * Reorder_lsf: enforces the minimum distance between the LSFs
     */
    private static void reorderLsf(int[] lsf)
    {
        int lsfMin = LSF_GAP;

        for(int i = 0; i < M; i++)
        {
            if(sub(lsf[i], lsfMin) < 0)
            {
                lsf[i] = lsfMin;
            }

            lsfMin = add(lsf[i], LSF_GAP);
        }
    }

    /**
     * Lsf_lsp: converts LSFs to LSPs (cosine domain)
     */
    private static void lsfLsp(int[] lsf, int[] lsp)
    {
        for(int i = 0; i < M; i++)
        {
            int ind = shr(lsf[i], 8);
            int off = lsf[i] & 0x00FF;
            int lTmp = lMult(sub(AMRTables.COS_TABLE[ind + 1], AMRTables.COS_TABLE[ind]), off);
            lsp[i] = add(AMRTables.COS_TABLE[ind], extractL(lShr(lTmp, 9)));
        }
    }

    /**
     * Lsp_lsf: converts LSPs (cosine domain) to LSFs
     */
    private static void lspLsf(int[] lsp, int[] lsf)
    {
        int ind = 63;

        for(int i = M - 1; i >= 0; i--)
        {
            while(sub(AMRTables.COS_TABLE[ind], lsp[i]) < 0)
            {
                ind--;
            }

            int lTmp = lMult(sub(lsp[i], AMRTables.COS_TABLE[ind]), AMRTables.SLOPE[ind]);
            lsf[i] = round(lShl(lTmp, 3));
            lsf[i] = add(lsf[i], shl(ind, 8));
        }
    }

    /**
     * D_plsf_3 for MR475
     */
    private void dPlsf3(int bfi, int[] indice, int offset, int[] lsp1Q)
    {
        int[] lsf1Q = mLsf1Q;

        if(bfi != 0)
        {
            for(int i = 0; i < M; i++)
            {
                lsf1Q[i] = add(mult(mPastLsfQ[i], ALPHA), mult(AMRTables.MEAN_LSF[i], ONE_ALPHA));
            }

            for(int i = 0; i < M; i++)
            {
                int temp = add(AMRTables.MEAN_LSF[i], mult(mPastRq[i], AMRTables.PRED_FAC[i]));
                mPastRq[i] = sub(lsf1Q[i], temp);
            }
        }
        else
        {
            int[] lsf1R = mTmp;
            int index = indice[offset];
            int pd = add(index, add(index, index));
            lsf1R[0] = AMRTables.DICO1_LSF[pd];
            lsf1R[1] = AMRTables.DICO1_LSF[pd + 1];
            lsf1R[2] = AMRTables.DICO1_LSF[pd + 2];

            index = shl(indice[offset + 1], 1);
            pd = add(index, add(index, index));
            lsf1R[3] = AMRTables.DICO2_LSF[pd];
            lsf1R[4] = AMRTables.DICO2_LSF[pd + 1];
            lsf1R[5] = AMRTables.DICO2_LSF[pd + 2];

            pd = shl(indice[offset + 2], 2);
            lsf1R[6] = AMRTables.MR515_3_LSF[pd];
            lsf1R[7] = AMRTables.MR515_3_LSF[pd + 1];
            lsf1R[8] = AMRTables.MR515_3_LSF[pd + 2];
            lsf1R[9] = AMRTables.MR515_3_LSF[pd + 3];

            for(int i = 0; i < M; i++)
            {
                int temp = add(AMRTables.MEAN_LSF[i], mult(mPastRq[i], AMRTables.PRED_FAC[i]));
                lsf1Q[i] = add(lsf1R[i], temp);
                mPastRq[i] = lsf1R[i];
            }
        }

        reorderLsf(lsf1Q);
        System.arraycopy(lsf1Q, 0, mPastLsfQ, 0, M);
        lsfLsp(lsf1Q, lsp1Q);
    }

    /**
     * Int_lpc_1to3: interpolates the LSPs and converts them to LP coefficients for the 4 subframes.
     */
    private void intLpc1to3(int[] lspOld, int[] lspNew, int[] az)
    {
        int[] lsp = mLsp;

        for(int i = 0; i < M; i++)
        {
            lsp[i] = add(shr(lspNew[i], 2), sub(lspOld[i], shr(lspOld[i], 2)));
        }

        lspAz(lsp, az, 0);

        for(int i = 0; i < M; i++)
        {
            lsp[i] = add(shr(lspOld[i], 1), shr(lspNew[i], 1));
        }

        lspAz(lsp, az, MP1);

        for(int i = 0; i < M; i++)
        {
            lsp[i] = add(shr(lspOld[i], 2), sub(lspNew[i], shr(lspNew[i], 2)));
        }

        lspAz(lsp, az, 2 * MP1);
        lspAz(lspNew, az, 3 * MP1);
    }

    /**
     * Lsp_Az: converts LSPs to LP coefficients.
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
     * Get_lsp_pol: polynomial coefficients from the even (offset 0) or odd (offset 1) LSPs.
     */
    private static void getLspPol(int[] lsp, int lspOffset, int[] f)
    {
        f[0] = lMult(4096, 2048);
        f[1] = lMsu(0, lsp[lspOffset], 512);
        int l = lspOffset + 2;
        int fi = 2;

        for(int i = 2; i <= 5; i++)
        {
            f[fi] = f[fi - 2];

            for(int j = 1; j < i; j++, fi--)
            {
                int hi = extractHi(f[fi - 1]);
                int lo = extractLo(f[fi - 1], hi);
                int t0 = mpy3216(hi, lo, lsp[l]);
                t0 = lShl(t0, 1);
                f[fi] = lAdd(f[fi], f[fi - 2]);
                f[fi] = lSub(f[fi], t0);
            }

            f[fi] = lMsu(f[fi], lsp[l], 512);
            fi += i;
            l += 2;
        }
    }

    /**
     * Dec_lag3 with flag4 set (MR475).  Sets mT0 and mT0Frac.
     */
    private void decLag3(int index, int t0Min, int t0Max, int iSubfr, int t0Prev)
    {
        if(iSubfr == 0)
        {
            if(sub(index, 197) < 0)
            {
                mT0 = add(mult(add(index, 2), 10923), 19);
                int i = add(add(mT0, mT0), mT0);
                mT0Frac = add(sub(index, i), 58);
            }
            else
            {
                mT0 = sub(index, 112);
                mT0Frac = 0;
            }
        }
        else
        {
            int tmpLag = t0Prev;

            if(sub(sub(tmpLag, t0Min), 5) > 0)
            {
                tmpLag = add(t0Min, 5);
            }

            if(sub(sub(t0Max, tmpLag), 4) > 0)
            {
                tmpLag = sub(t0Max, 4);
            }

            if(sub(index, 4) < 0)
            {
                mT0 = add(sub(tmpLag, 5), index);
                mT0Frac = 0;
            }
            else if(sub(index, 12) < 0)
            {
                int i = sub(mult(sub(index, 5), 10923), 1);
                mT0 = add(i, tmpLag);
                i = add(add(i, i), i);
                mT0Frac = sub(sub(index, 9), i);
            }
            else
            {
                mT0 = add(add(sub(index, 12), tmpLag), 1);
                mT0Frac = 0;
            }
        }
    }

    /**
     * Pred_lt_3or6 with 1/3 resolution (flag3 set).
     *
     * @param exc excitation buffer
     * @param offset of exc[0] in the buffer
     */
    private static void predLt3or6(int[] exc, int offset, int t0, int frac)
    {
        int x0 = offset - t0;
        frac = negate(frac);
        frac = shl(frac, 1);

        if(frac < 0)
        {
            frac = add(frac, UP_SAMP_MAX);
            x0--;
        }

        int c2Offset = sub(UP_SAMP_MAX, frac);

        for(int j = 0; j < L_SUBFR; j++)
        {
            int x1 = x0++;
            int x2 = x0;
            int s = 0;

            for(int i = 0, k = 0; i < L_INTER10; i++, k += UP_SAMP_MAX)
            {
                s = lMac(s, exc[x1 - i], INTER_6[frac + k]);
                s = lMac(s, exc[x2 + i], INTER_6[c2Offset + k]);
            }

            exc[offset + j] = round(s);
        }
    }

    /**
     * decode_2i40_9bits: algebraic codebook with 2 pulses in a 40 sample subframe.
     */
    private static void decode2i40x9bits(int subNr, int sign, int index, int[] cod)
    {
        int j = shr(index & 64, 6);
        int i = index & 7;
        i = add(i, shl(i, 2));
        int k = AMRTables.START_POS[add(shl(j, 3), shl(subNr, 1))];
        int pos0 = add(i, k);

        index = shr(index, 3);
        i = index & 7;
        i = add(i, shl(i, 2));
        k = AMRTables.START_POS[add(add(shl(j, 3), shl(subNr, 1)), 1)];
        int pos1 = add(i, k);

        Arrays.fill(cod, 0, L_SUBFR, 0);

        for(int n = 0; n < 2; n++)
        {
            i = sign & 1;
            sign = shr(sign, 1);
            cod[n == 0 ? pos0 : pos1] = i != 0 ? 8191 : -8192;
        }
    }

    /**
     * Dec_gain for MR475.  Sets mGainPit and mGainCode.
     */
    private void decGain(int index, int[] code, int evenSubfr)
    {
        index = shl(index, 2);
        index = add(index, shl(sub(1, evenSubfr), 1));
        mGainPit = AMRTables.TABLE_GAIN_MR475[index];
        int gCode = AMRTables.TABLE_GAIN_MR475[index + 1];

        log2(gCode, mPair);
        int exp = sub(mPair[0], 12);
        int frac = mPair[1];
        int quaEnerMR122 = add(shrR(frac, 5), shl(exp, 10));
        int lTmp = mpy3216(exp, frac, 24660);
        int quaEner = round(lShl(lTmp, 13));

        gcPred(code, mPair);
        int gcode0 = extractL(pow2(14, mPair[1]));
        lTmp = lMult(gCode, gcode0);
        lTmp = lShr(lTmp, sub(10, mPair[0]));
        mGainCode = extractH(lTmp);

        gcPredUpdate(quaEnerMR122, quaEner);
    }

    /**
     * gc_pred for MR475: predicted code gain.
     *
     * @param result receives the exponent at index 0 and fraction at index 1 of the predicted gain
     */
    private void gcPred(int[] code, int[] result)
    {
        int enerCode = lMac(0, code[0], code[0]);

        for(int i = 1; i < L_SUBFR; i++)
        {
            enerCode = lMac(enerCode, code[i], code[i]);
        }

        int expCode = normL(enerCode);
        enerCode = lShl(enerCode, expCode);
        log2Norm(enerCode, expCode, result);
        int lTmp = mpy3216(result[0], result[1], -24660);
        lTmp = lMac(lTmp, 16678, 64);
        lTmp = lShl(lTmp, 10);

        for(int i = 0; i < 4; i++)
        {
            lTmp = lMac(lTmp, PRED[i], mPastQuaEn[i]);
        }

        int gcode0 = extractH(lTmp);
        lTmp = lMult(gcode0, 5443);
        lTmp = lShr(lTmp, 8);
        result[0] = extractHi(lTmp);
        result[1] = extractLo(lTmp, result[0]);
    }

    /**
     * gc_pred_update
     */
    private void gcPredUpdate(int quaEnerMR122, int quaEner)
    {
        for(int i = 3; i > 0; i--)
        {
            mPastQuaEn[i] = mPastQuaEn[i - 1];
            mPastQuaEnMR122[i] = mPastQuaEnMR122[i - 1];
        }

        mPastQuaEnMR122[0] = quaEnerMR122;
        mPastQuaEn[0] = quaEner;
    }

    /**
     * ec_gain_pitch: concealed pitch gain
     */
    private int ecGainPitch(int state)
    {
        int tmp = gmedN(mPbuf, 0, 5);

        if(sub(tmp, mPastGainPit) > 0)
        {
            tmp = mPastGainPit;
        }

        return mult(tmp, PDOWN[state]);
    }

    /**
     * ec_gain_pitch_update
     */
    private int ecGainPitchUpdate(int bfi, int prevBf, int gainPitch)
    {
        if(bfi == 0)
        {
            if(prevBf != 0 && sub(gainPitch, mPrevGp) > 0)
            {
                gainPitch = mPrevGp;
            }

            mPrevGp = gainPitch;
        }

        mPastGainPit = gainPitch;

        if(sub(mPastGainPit, 16384) > 0)
        {
            mPastGainPit = 16384;
        }

        System.arraycopy(mPbuf, 1, mPbuf, 0, 4);
        mPbuf[4] = mPastGainPit;
        return gainPitch;
    }

    /**
     * ec_gain_code: concealed code gain, also updating the gain predictor with the limited average energy.
     */
    private int ecGainCode(int state)
    {
        int tmp = gmedN(mGbuf, 0, 5);

        if(sub(tmp, mPastGainCode) > 0)
        {
            tmp = mPastGainCode;
        }

        tmp = mult(tmp, CDOWN[state]);

        //gc_pred_average_limited
        int avPredEn = 0;

        for(int i = 0; i < NPRED; i++)
        {
            avPredEn = add(avPredEn, mPastQuaEnMR122[i]);
        }

        avPredEn = mult(avPredEn, 8192);

        if(sub(avPredEn, MIN_ENERGY_MR122) < 0)
        {
            avPredEn = MIN_ENERGY_MR122;
        }

        int enerAvgMR122 = avPredEn;
        avPredEn = 0;

        for(int i = 0; i < NPRED; i++)
        {
            avPredEn = add(avPredEn, mPastQuaEn[i]);
        }

        avPredEn = mult(avPredEn, 8192);

        if(sub(avPredEn, MIN_ENERGY) < 0)
        {
            avPredEn = MIN_ENERGY;
        }

        gcPredUpdate(enerAvgMR122, avPredEn);
        return tmp;
    }

    /**
     * ec_gain_code_update
     */
    private int ecGainCodeUpdate(int bfi, int prevBf, int gainCode)
    {
        if(bfi == 0)
        {
            if(prevBf != 0 && sub(gainCode, mPrevGc) > 0)
            {
                gainCode = mPrevGc;
            }

            mPrevGc = gainCode;
        }

        mPastGainCode = gainCode;
        System.arraycopy(mGbuf, 1, mGbuf, 0, 4);
        mGbuf[4] = gainCode;
        return gainCode;
    }

    /**
     * Int_lsf: LSF interpolation for the subframe
     */
    private static void intLsf(int[] lsfOld, int[] lsfNew, int iSubfr, int[] lsfOut)
    {
        for(int i = 0; i < M; i++)
        {
            if(iSubfr == 0)
            {
                lsfOut[i] = add(sub(lsfOld[i], shr(lsfOld[i], 2)), shr(lsfNew[i], 2));
            }
            else if(iSubfr == 40)
            {
                lsfOut[i] = add(shr(lsfOld[i], 1), shr(lsfNew[i], 1));
            }
            else if(iSubfr == 80)
            {
                lsfOut[i] = add(shr(lsfOld[i], 2), sub(lsfNew[i], shr(lsfNew[i], 2)));
            }
            else
            {
                lsfOut[i] = lsfNew[i];
            }
        }
    }

    /**
     * Cb_gain_average for MR475
     */
    private int cbGainAverage(int gainCode, int[] lsp, int[] lspAver, int bfi, int prevBf, int pdfi, int prevPdf,
                              int inBackgroundNoise, int voicedHangover)
    {
        int cbGainMix = gainCode;

        System.arraycopy(mCbGainHistory, 1, mCbGainHistory, 0, L_CBGAINHIST - 1);
        mCbGainHistory[L_CBGAINHIST - 1] = gainCode;

        int[] tmp = mTmp;

        for(int i = 0; i < M; i++)
        {
            int tmp1 = absS(sub(lspAver[i], lsp[i]));
            int shift1 = sub(normS(tmp1), 1);
            tmp1 = shl(tmp1, shift1);
            int shift2 = normS(lspAver[i]);
            int tmp2 = shl(lspAver[i], shift2);
            tmp[i] = divS(tmp1, tmp2);
            int shift = sub(add(2, shift1), shift2);

            if(shift >= 0)
            {
                tmp[i] = shr(tmp[i], shift);
            }
            else
            {
                tmp[i] = shl(tmp[i], negate(shift));
            }
        }

        int diff = tmp[0];

        for(int i = 1; i < M; i++)
        {
            diff = add(diff, tmp[i]);
        }

        if(sub(diff, 5325) > 0)
        {
            mHangVar = add(mHangVar, 1);
        }
        else
        {
            mHangVar = 0;
        }

        if(sub(mHangVar, 10) > 0)
        {
            mHangCount = 0;
        }

        int bgMix;
        int threshold = (((pdfi != 0 && prevPdf != 0) || bfi != 0 || prevBf != 0) && sub(voicedHangover, 1) > 0 &&
            inBackgroundNoise != 0) ? 4506 : 3277;
        int tmpDiff = sub(diff, threshold);
        int tmp1 = tmpDiff > 0 ? tmpDiff : 0;

        if(sub(2048, tmp1) < 0)
        {
            bgMix = 8192;
        }
        else
        {
            bgMix = shl(tmp1, 2);
        }

        if(sub(mHangCount, 40) < 0 || sub(diff, 5325) > 0)
        {
            bgMix = 8192;
        }

        int lSum = lMult(6554, mCbGainHistory[2]);

        for(int i = 3; i < L_CBGAINHIST; i++)
        {
            lSum = lMac(lSum, 6554, mCbGainHistory[i]);
        }

        int cbGainMean = round(lSum);

        if((bfi != 0 || prevBf != 0) && inBackgroundNoise != 0)
        {
            lSum = lMult(4681, mCbGainHistory[0]);

            for(int i = 1; i < L_CBGAINHIST; i++)
            {
                lSum = lMac(lSum, 4681, mCbGainHistory[i]);
            }

            cbGainMean = round(lSum);
        }

        lSum = lMult(bgMix, cbGainMix);
        lSum = lMac(lSum, 8192, cbGainMean);
        lSum = lMsu(lSum, bgMix, cbGainMean);
        cbGainMix = round(lShl(lSum, 2));

        mHangCount = add(mHangCount, 1);
        return cbGainMix;
    }

    /**
     * ph_disp: adaptive phase dispersion of the innovation and computation of the total excitation.
     */
    private void phDisp(int[] x, int cbGain, int ltpGain, int[] inno, int pitchFac, int tmpShift)
    {
        System.arraycopy(mGainMem, 0, mGainMem, 1, PHDGAINMEMSIZE - 1);
        mGainMem[0] = ltpGain;

        int impNr;

        if(sub(ltpGain, PHDTHR2LTP) < 0)
        {
            impNr = sub(ltpGain, PHDTHR1LTP) > 0 ? 1 : 0;
        }
        else
        {
            impNr = 2;
        }

        int tmp1 = round(lShl(lMult(mPhPrevCbGain, ONFACTPLUS1), 2));

        if(sub(cbGain, tmp1) > 0)
        {
            mPhOnset = ONLENGTH;
        }
        else if(mPhOnset > 0)
        {
            mPhOnset = sub(mPhOnset, 1);
        }

        if(mPhOnset == 0)
        {
            int i1 = 0;

            for(int i = 0; i < PHDGAINMEMSIZE; i++)
            {
                if(sub(mGainMem[i], PHDTHR1LTP) < 0)
                {
                    i1 = add(i1, 1);
                }
            }

            if(sub(i1, 2) > 0)
            {
                impNr = 0;
            }
        }

        if(sub(impNr, add(mPhPrevState, 1)) > 0 && mPhOnset == 0)
        {
            impNr = sub(impNr, 1);
        }

        if(sub(impNr, 2) < 0 && mPhOnset > 0)
        {
            impNr = add(impNr, 1);
        }

        if(sub(cbGain, 10) < 0)
        {
            impNr = 2;
        }

        if(mPhLockFull)
        {
            impNr = 0;
        }

        mPhPrevState = impNr;
        mPhPrevCbGain = cbGain;

        if(sub(impNr, 2) < 0)
        {
            int nze = 0;

            for(int i = 0; i < L_SUBFR; i++)
            {
                if(inno[i] != 0)
                {
                    mPsPoss[nze] = i;
                    nze = add(nze, 1);
                }

                mInnoSav[i] = inno[i];
                inno[i] = 0;
            }

            short[] phImp = impNr == 0 ? AMRTables.PH_IMP_LOW : AMRTables.PH_IMP_MID;

            for(int nPulse = 0; nPulse < nze; nPulse++)
            {
                int ppos = mPsPoss[nPulse];
                int j = 0;

                for(int i = ppos; i < L_SUBFR; i++)
                {
                    int tmp = mult(mInnoSav[ppos], phImp[j++]);
                    inno[i] = add(inno[i], tmp);
                }

                for(int i = 0; i < ppos; i++)
                {
                    int tmp = mult(mInnoSav[ppos], phImp[j++]);
                    inno[i] = add(inno[i], tmp);
                }
            }
        }

        for(int i = 0; i < L_SUBFR; i++)
        {
            int lTemp = lMult(x[i], pitchFac);
            lTemp = lMac(lTemp, inno[i], cbGain);
            lTemp = lShl(lTemp, tmpShift);
            x[i] = round(lTemp);
        }
    }

    /**
     * Ex_ctrl: excitation energy control for concealed frames in background noise.
     */
    private static void exCtrl(int[] excitation, int excEnergy, int[] exEnergyHist, int voicedHangover, int prevBfi,
                               boolean carefulFlag)
    {
        int avgEnergy = gmedN(exEnergyHist, 0, 9);
        int prevEnergy = shr(add(exEnergyHist[7], exEnergyHist[8]), 1);

        if(sub(exEnergyHist[8], prevEnergy) < 0)
        {
            prevEnergy = exEnergyHist[8];
        }

        if(sub(excEnergy, avgEnergy) < 0 && sub(excEnergy, 5) > 0)
        {
            int testEnergy = shl(prevEnergy, 2);

            if(sub(voicedHangover, 7) < 0 || prevBfi != 0)
            {
                testEnergy = sub(testEnergy, prevEnergy);
            }

            if(sub(avgEnergy, testEnergy) > 0)
            {
                avgEnergy = testEnergy;
            }

            int exp = normS(excEnergy);
            excEnergy = shl(excEnergy, exp);
            excEnergy = divS(16383, excEnergy);
            int t0 = lMult(avgEnergy, excEnergy);
            t0 = lShr(t0, sub(20, exp));

            if(lSub(t0, 32767) > 0)
            {
                t0 = 32767;
            }

            int scaleFactor = extractL(t0);

            if(carefulFlag && sub(scaleFactor, 3072) > 0)
            {
                scaleFactor = 3072;
            }

            for(int i = 0; i < L_SUBFR; i++)
            {
                t0 = lMult(scaleFactor, excitation[i]);
                t0 = lShr(t0, 11);
                excitation[i] = extractL(t0);
            }
        }
    }

    /**
     * energy_old: signal energy computed with the signal scaled down to avoid overflow
     */
    private static int energyOld(int[] in, int length)
    {
        int temp = shr(in[0], 2);
        int s = lMult(temp, temp);

        for(int i = 1; i < length; i++)
        {
            temp = shr(in[i], 2);
            s = lMac(s, temp, temp);
        }

        return s;
    }

    /**
     * energy_new: signal energy scaled down by 16, falling back to energy_old on overflow
     */
    private static int energyNew(int[] in, int length)
    {
        int s = lMult(in[0], in[0]);

        for(int i = 1; i < length; i++)
        {
            s = lMac(s, in[i], in[i]);
        }

        if(lSub(s, MAX_32) == 0)
        {
            return energyOld(in, length);
        }

        return lShr(s, 4);
    }

    /**
     * agc2: scales the output signal to the energy of the input signal
     */
    private static void agc2(int[] sigIn, int[] sigOut, int length)
    {
        int s = energyNew(sigOut, length);

        if(s == 0)
        {
            return;
        }

        int exp = sub(normL(s), 1);
        int gainOut = round(lShl(s, exp));
        int g0;
        s = energyNew(sigIn, length);

        if(s == 0)
        {
            g0 = 0;
        }
        else
        {
            int i = normL(s);
            int gainIn = round(lShl(s, i));
            exp = sub(exp, i);
            s = divS(gainOut, gainIn);
            s = lShl(s, 7);
            s = lShr(s, exp);
            s = invSqrt(s);
            g0 = round(lShl(s, 9));
        }

        for(int i = 0; i < length; i++)
        {
            sigOut[i] = extractH(lShl(lMult(sigOut[i], g0), 3));
        }
    }

    /**
     * agc: adaptive gain control of the post filtered signal
     */
    private void agc(int[] sigIn, int sigInOffset, int[] sigOut, int sigOutOffset, int length)
    {
        int[] in = mInnoSav;
        int[] out = mPsPoss;
        System.arraycopy(sigIn, sigInOffset, in, 0, length);
        System.arraycopy(sigOut, sigOutOffset, out, 0, length);

        int s = energyNew(out, length);

        if(s == 0)
        {
            mAgcPastGain = 0;
            return;
        }

        int exp = sub(normL(s), 1);
        int gainOut = round(lShl(s, exp));
        int g0;
        s = energyNew(in, length);

        if(s == 0)
        {
            g0 = 0;
        }
        else
        {
            int i = normL(s);
            int gainIn = round(lShl(s, i));
            exp = sub(exp, i);
            s = divS(gainOut, gainIn);
            s = lShl(s, 7);
            s = lShr(s, exp);
            s = invSqrt(s);
            i = round(lShl(s, 9));
            g0 = mult(i, sub(32767, AGC_FAC));
        }

        int gain = mAgcPastGain;

        for(int i = 0; i < length; i++)
        {
            gain = mult(gain, AGC_FAC);
            gain = add(gain, g0);
            sigOut[sigOutOffset + i] = extractH(lShl(lMult(sigOut[sigOutOffset + i], gain), 3));
        }

        mAgcPastGain = gain;
    }

    /**
     * Syn_filt: synthesis filter 1/A(z).  The memory is copied before filtering, so it may overlap the input or
     * output buffers.
     *
     * @return true if the filtering saturated (the reference Overflow flag)
     */
    private boolean synFilt(int[] a, int aOffset, int[] x, int xOffset, int[] y, int yOffset, int lg, int[] mem,
                            int memOffset, boolean update)
    {
        int[] tmp = mSynTmp;
        System.arraycopy(mem, memOffset, tmp, 0, M);
        boolean overflow = false;

        for(int i = 0; i < lg; i++)
        {
            long s = 2L * x[xOffset + i] * a[aOffset];

            if(s == 0x80000000L)
            {
                overflow = true;
                s = MAX_32;
            }

            for(int j = 1; j <= M; j++)
            {
                long product = 2L * a[aOffset + j] * tmp[M + i - j];

                if(product == 0x80000000L)
                {
                    overflow = true;
                    product = MAX_32;
                }

                s -= product;

                if(s > MAX_32)
                {
                    overflow = true;
                    s = MAX_32;
                }
                else if(s < Integer.MIN_VALUE)
                {
                    overflow = true;
                    s = Integer.MIN_VALUE;
                }
            }

            //L_shl(s, 3)
            for(int k = 0; k < 3; k++)
            {
                if(s > 0x3FFFFFFFL)
                {
                    overflow = true;
                    s = MAX_32;
                    break;
                }
                else if(s < -0x40000000L)
                {
                    overflow = true;
                    s = Integer.MIN_VALUE;
                    break;
                }

                s *= 2;
            }

            //round(s)
            long rounded = s + 0x8000L;

            if(rounded > MAX_32)
            {
                overflow = true;
                rounded = MAX_32;
            }

            tmp[M + i] = (short)(rounded >> 16);
        }

        System.arraycopy(tmp, M, y, yOffset, lg);

        if(update)
        {
            System.arraycopy(y, yOffset + lg - M, mem, memOffset, M);
        }

        return overflow;
    }

    /**
     * Bgn_scd: background noise detection
     *
     * @return 1 if the frame is background noise
     */
    private int bgnScd(int[] ltpGainHist, int[] speech)
    {
        int s = 0;

        for(int i = 0; i < L_FRAME; i++)
        {
            s = lMac(s, speech[i], speech[i]);
        }

        s = lShl(s, 2);
        int currEnergy = extractH(s);

        int frameEnergyMin = 32767;

        for(int i = 0; i < L_ENERGYHIST; i++)
        {
            if(sub(mFrameEnergyHist[i], frameEnergyMin) < 0)
            {
                frameEnergyMin = mFrameEnergyHist[i];
            }
        }

        int noiseFloor = shl(frameEnergyMin, 4);
        int maxEnergy = mFrameEnergyHist[0];

        for(int i = 1; i < L_ENERGYHIST - 4; i++)
        {
            if(sub(maxEnergy, mFrameEnergyHist[i]) < 0)
            {
                maxEnergy = mFrameEnergyHist[i];
            }
        }

        int maxEnergyLastPart = mFrameEnergyHist[2 * L_ENERGYHIST / 3];

        for(int i = 2 * L_ENERGYHIST / 3 + 1; i < L_ENERGYHIST; i++)
        {
            if(sub(maxEnergyLastPart, mFrameEnergyHist[i]) < 0)
            {
                maxEnergyLastPart = mFrameEnergyHist[i];
            }
        }

        int inbgNoise = 0;

        if(sub(maxEnergy, LOWERNOISELIMIT) > 0 && sub(currEnergy, FRAMEENERGYLIMIT) < 0 &&
            sub(currEnergy, LOWERNOISELIMIT) > 0 &&
            (sub(currEnergy, noiseFloor) < 0 || sub(maxEnergyLastPart, UPPERNOISELIMIT) < 0))
        {
            if(sub(add(mBgHangover, 1), 30) > 0)
            {
                mBgHangover = 30;
            }
            else
            {
                mBgHangover = add(mBgHangover, 1);
            }
        }
        else
        {
            mBgHangover = 0;
        }

        if(sub(mBgHangover, 1) > 0)
        {
            inbgNoise = 1;
        }

        System.arraycopy(mFrameEnergyHist, 1, mFrameEnergyHist, 0, L_ENERGYHIST - 1);
        mFrameEnergyHist[L_ENERGYHIST - 1] = currEnergy;

        int ltpLimit = 13926;

        if(sub(mBgHangover, 8) > 0)
        {
            ltpLimit = 15565;
        }

        if(sub(mBgHangover, 15) > 0)
        {
            ltpLimit = 16383;
        }

        boolean prevVoiced = sub(gmedN(ltpGainHist, 4, 5), ltpLimit) > 0;

        if(sub(mBgHangover, 20) > 0)
        {
            prevVoiced = sub(gmedN(ltpGainHist, 0, 9), ltpLimit) > 0;
        }

        if(prevVoiced)
        {
            mVoicedHangover = 0;
        }
        else
        {
            int temp = add(mVoicedHangover, 1);
            mVoicedHangover = sub(temp, 10) > 0 ? 10 : temp;
        }

        return inbgNoise;
    }

    /**
     * lsp_avg: running average of the LSFs
     */
    private void lspAvg(int[] lsp)
    {
        for(int i = 0; i < M; i++)
        {
            int lTmp = lDepositH(mLspMeanSave[i]);
            lTmp = lMsu(lTmp, EXPCONST, mLspMeanSave[i]);
            lTmp = lMac(lTmp, EXPCONST, lsp[i]);
            mLspMeanSave[i] = round(lTmp);
        }
    }

    /**
     * Post_Filter: formant post filter, tilt compensation and adaptive gain control
     */
    private void postFilter(int[] syn, int[] az4)
    {
        int[] synthBuf = mSynthBuf;
        System.arraycopy(syn, 0, synthBuf, M, L_FRAME);
        int az = 0;

        for(int iSubfr = 0; iSubfr < L_FRAME; iSubfr += L_SUBFR)
        {
            weightAi(az4, az, GAMMA3, mAp3);
            weightAi(az4, az, GAMMA4, mAp4);

            //Residu
            for(int i = 0; i < L_SUBFR; i++)
            {
                int s = lMult(synthBuf[M + iSubfr + i], mAp3[0]);

                for(int j = 1; j <= M; j++)
                {
                    s = lMac(s, mAp3[j], synthBuf[M + iSubfr + i - j]);
                }

                s = lShl(s, 3);
                mRes2[i] = round(s);
            }

            int[] h = mH;
            System.arraycopy(mAp3, 0, h, 0, MP1);
            Arrays.fill(h, MP1, L_H, 0);
            synFilt(mAp4, 0, h, 0, h, 0, L_H, h, MP1, false);

            int lTmp = lMult(h[0], h[0]);

            for(int i = 1; i < L_H; i++)
            {
                lTmp = lMac(lTmp, h[i], h[i]);
            }

            int temp1 = extractH(lTmp);
            lTmp = lMult(h[0], h[1]);

            for(int i = 1; i < L_H - 1; i++)
            {
                lTmp = lMac(lTmp, h[i], h[i + 1]);
            }

            int temp2 = extractH(lTmp);

            if(temp2 <= 0)
            {
                temp2 = 0;
            }
            else
            {
                temp2 = mult(temp2, MU);
                temp2 = divS(temp2, temp1);
            }

            preemphasis(mRes2, temp2, L_SUBFR);
            synFilt(mAp4, 0, mRes2, 0, syn, iSubfr, L_SUBFR, mMemSynPst, 0, true);
            agc(synthBuf, M + iSubfr, syn, iSubfr, L_SUBFR);
            az += MP1;
        }

        System.arraycopy(synthBuf, L_FRAME, synthBuf, 0, M);
    }

    /**
     * Weight_Ai: spectral expansion of the LP coefficients
     */
    private static void weightAi(int[] a, int aOffset, int[] fac, int[] aExp)
    {
        aExp[0] = a[aOffset];

        for(int i = 1; i <= M; i++)
        {
            aExp[i] = round(lMult(a[aOffset + i], fac[i - 1]));
        }
    }

    /**
     * preemphasis: tilt compensation filter
     */
    private void preemphasis(int[] signal, int g, int length)
    {
        int p1 = length - 1;
        int temp = signal[p1];

        for(int i = 0; i <= length - 2; i++)
        {
            signal[p1] = sub(signal[p1], mult(g, signal[p1 - 1]));
            p1--;
        }

        signal[p1] = sub(signal[p1], mult(g, mPreemphMem));
        mPreemphMem = temp;
    }

    /**
     * Post_Process: 2nd order high pass filter with a cut off frequency of 60 Hz and an up-scaling by 2
     */
    private void postProcess(int[] signal)
    {
        for(int i = 0; i < L_FRAME; i++)
        {
            int x2 = mX1;
            mX1 = mX0;
            mX0 = signal[i];

            int lTmp = mpy3216(mY1Hi, mY1Lo, HP_A[1]);
            lTmp = lAdd(lTmp, mpy3216(mY2Hi, mY2Lo, HP_A[2]));
            lTmp = lMac(lTmp, mX0, HP_B[0]);
            lTmp = lMac(lTmp, mX1, HP_B[1]);
            lTmp = lMac(lTmp, x2, HP_B[2]);
            lTmp = lShl(lTmp, 2);

            signal[i] = round(lShl(lTmp, 1));

            mY2Hi = mY1Hi;
            mY2Lo = mY1Lo;
            mY1Hi = extractHi(lTmp);
            mY1Lo = extractLo(lTmp, mY1Hi);
        }
    }
}
