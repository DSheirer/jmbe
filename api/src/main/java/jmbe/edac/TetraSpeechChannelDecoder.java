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
 * TETRA speech traffic channel (TCH/S) decoder for the ACELP and AMR 4.75 kbps speech codecs (ETSI EN 300 395-2
 * clauses 6 and 11).  This is a transcription of the ETSI reference channel decoder (cdec_tet.c and sub_cd.c of the
 * channel coding C code): matrix de-interleaving, soft decision Viterbi decoding of the punctured rate 1/3, 16-state
 * mother code, CRC check and reordering of the sensitivity classes into speech frames.
 *
 * A normal TCH/S time slot carries 432 type-4 bits: two 137-bit ACELP frames or three 95-bit AMR frames.  When the
 * first half of the slot is stolen for signalling (STCH), the second half slot (block 2) carries one ACELP frame (the
 * second) or two AMR frames.
 *
 * Soft bits are values in the range -127 to 127 where a positive value is a 0 bit and a negative value is a 1 bit.
 */
public final class TetraSpeechChannelDecoder
{
    /**
     * Number of type-4 bits in a TCH/S time slot
     */
    public static final int SLOT_BITS = 432;

    /**
     * Number of type-4 bits in a half slot (block)
     */
    public static final int BLOCK_BITS = 216;

    private static final int K = 5;
    private static final int STATES = 1 << (K - 1);
    private static final int DECODING_DELAY = 30;
    private static final int PERIOD = 8;
    private static final int G1 = 0x1F;
    private static final int G2 = 0x1B;
    private static final int G3 = 0x15;
    private static final int CRC_SIZE = 8;
    private static final int FS_CRC_SIZE = 4;
    private static final int LINES = 24;
    private static final int COLUMNS = 18;
    private static final int[][] PREVIOUS = new int[STATES][2];
    private static final int[][] T1 = new int[STATES][2];
    private static final int[][] T2 = new int[STATES][2];
    private static final int[][] T3 = new int[STATES][2];

    static
    {
        //Init_Rcpc_Decoding: description of the trellis
        int msbBit = 1 << (K - 2);
        int lsbBits = msbBit - 1;

        for(int arrival = 0; arrival < STATES; arrival++)
        {
            int msb = arrival & msbBit;
            int msbsStarting = arrival & lsbBits;

            for(int lsb = 0; lsb <= 1; lsb++)
            {
                int starting = (msbsStarting << 1) + lsb;
                PREVIOUS[arrival][lsb] = starting;
                int involved = (msb << 1) + starting;
                T1[arrival][lsb] = combination(involved, G1);
                T2[arrival][lsb] = combination(involved, G2);
                T3[arrival][lsb] = combination(involved, G3);
            }
        }
    }

    /**
     * Speech codec carried by the traffic channel
     */
    public enum Codec
    {
        /**
         * TETRA ACELP 4567 bps codec (EN 300 395-2 clause 4): two 137-bit frames per slot
         */
        ACELP(new Configuration(2, 137, 51, 56, 30, 168, 162,
            TetraSpeechChannelTables.TAB0_ACELP, TetraSpeechChannelTables.TAB1_ACELP,
            TetraSpeechChannelTables.TAB2_ACELP, TetraSpeechChannelTables.A1_ACELP,
            TetraSpeechChannelTables.A2_ACELP,
            new short[][]{TetraSpeechChannelTables.TAB_CRC1_ACELP, TetraSpeechChannelTables.TAB_CRC2_ACELP,
                TetraSpeechChannelTables.TAB_CRC3_ACELP, TetraSpeechChannelTables.TAB_CRC4_ACELP,
                TetraSpeechChannelTables.TAB_CRC5_ACELP, TetraSpeechChannelTables.TAB_CRC6_ACELP,
                TetraSpeechChannelTables.TAB_CRC7_ACELP, TetraSpeechChannelTables.TAB_CRC8_ACELP},
            1, new short[]{51}, new short[]{56}, new short[]{30}, 84, 81,
            new short[][]{TetraSpeechChannelTables.TAB0_ACELP}, new short[][]{TetraSpeechChannelTables.TAB1_ACELP},
            new short[][]{TetraSpeechChannelTables.TAB2_ACELP}, TetraSpeechChannelTables.FS_A1_ACELP,
            TetraSpeechChannelTables.FS_A2_ACELP,
            new short[][]{TetraSpeechChannelTables.FS_TAB_CRC1_ACELP, TetraSpeechChannelTables.FS_TAB_CRC2_ACELP,
                TetraSpeechChannelTables.FS_TAB_CRC3_ACELP, TetraSpeechChannelTables.FS_TAB_CRC4_ACELP},
            new short[][]{{}}, new short[0])),

        /**
         * AMR 4.75 kbps codec (EN 300 395-2 clause 9): three 95-bit frames per slot
         */
        AMR(new Configuration(3, 95, 45, 30, 20, 135, 162,
            TetraSpeechChannelTables.TAB0_AMR, TetraSpeechChannelTables.TAB1_AMR,
            TetraSpeechChannelTables.TAB2_AMR, TetraSpeechChannelTables.A1_AMR, TetraSpeechChannelTables.A2_AMR,
            new short[][]{TetraSpeechChannelTables.TAB_CRC1_AMR, TetraSpeechChannelTables.TAB_CRC2_AMR,
                TetraSpeechChannelTables.TAB_CRC3_AMR, TetraSpeechChannelTables.TAB_CRC4_AMR,
                TetraSpeechChannelTables.TAB_CRC5_AMR, TetraSpeechChannelTables.TAB_CRC6_AMR,
                TetraSpeechChannelTables.TAB_CRC7_AMR, TetraSpeechChannelTables.TAB_CRC8_AMR},
            2, TetraSpeechChannelTables.FS_N0_AMR, TetraSpeechChannelTables.FS_N1_AMR,
            TetraSpeechChannelTables.FS_N2_AMR, 57, 77, TetraSpeechChannelTables.FS_TAB0_AMR,
            TetraSpeechChannelTables.FS_TAB1_AMR, TetraSpeechChannelTables.FS_TAB2_AMR,
            TetraSpeechChannelTables.FS_A1_AMR, TetraSpeechChannelTables.FS_A2_AMR,
            new short[][]{TetraSpeechChannelTables.FS_TAB_CRC1_AMR, TetraSpeechChannelTables.FS_TAB_CRC2_AMR,
                TetraSpeechChannelTables.FS_TAB_CRC3_AMR, TetraSpeechChannelTables.FS_TAB_CRC4_AMR},
            TetraSpeechChannelTables.FS_FIXED_BIT_TAB_AMR, TetraSpeechChannelTables.FS_FIXED_BIT_LIST_AMR));

        private final Configuration mConfiguration;

        Codec(Configuration configuration)
        {
            mConfiguration = configuration;
        }

        /**
         * Number of speech bits in each frame
         */
        public int getFrameBits()
        {
            return mConfiguration.frameLength;
        }

        /**
         * Number of speech frames carried in a normal (not stolen) time slot
         */
        public int getFramesPerSlot()
        {
            return mConfiguration.framesPerSlot;
        }
    }

    /**
     * Decoded speech frames from one time slot.
     */
    public static final class Result
    {
        private final int[][] mFrames;
        private final boolean[] mBadFrames;
        private final int mBitErrors;
        private final boolean mCrcValid;

        private Result(int[][] frames, boolean[] badFrames, int bitErrors, boolean crcValid)
        {
            mFrames = frames;
            mBadFrames = badFrames;
            mBitErrors = bitErrors;
            mCrcValid = crcValid;
        }

        /**
         * Speech frames, one array of speech bits (0 or 1) for each frame in the slot.  A stolen frame contains zeros.
         */
        public int[][] getFrames()
        {
            return mFrames;
        }

        /**
         * Bad frame indicators, one for each frame.  A frame is bad when the CRC check fails or the frame was stolen.
         */
        public boolean[] getBadFrames()
        {
            return mBadFrames;
        }

        /**
         * Number of channel bit errors corrected in the convolutionally coded classes 1 and 2, measured by
         * re-encoding the decoded bits and comparing them with the received bits.
         */
        public int getBitErrors()
        {
            return mBitErrors;
        }

        /**
         * Indicates if the CRC over the class 2 bits is valid
         */
        public boolean isCrcValid()
        {
            return mCrcValid;
        }
    }

    private TetraSpeechChannelDecoder()
    {
    }

    /**
     * Converts packed type-4 bits (MSB first) into soft bits.
     *
     * @param data packed bits
     * @param bitCount number of bits to convert
     * @return soft bits: 127 for a 0 bit and -127 for a 1 bit
     */
    public static int[] toSoftBits(byte[] data, int bitCount)
    {
        if(data == null || data.length * 8 < bitCount)
        {
            throw new IllegalArgumentException("Data must contain at least " + bitCount + " bits");
        }

        int[] soft = new int[bitCount];

        for(int x = 0; x < bitCount; x++)
        {
            soft[x] = ((data[x / 8] >> (7 - (x % 8))) & 1) == 1 ? -127 : 127;
        }

        return soft;
    }

    /**
     * Decodes a normal TCH/S time slot.
     *
     * @param codec carried in the slot
     * @param softBits 432 type-4 soft bits for the slot (blocks 1 and 2)
     * @return decoded frames
     */
    public static Result decodeSlot(Codec codec, int[] softBits)
    {
        if(softBits == null || softBits.length < SLOT_BITS)
        {
            throw new IllegalArgumentException("Time slot requires " + SLOT_BITS + " soft bits");
        }

        return decode(codec, softBits, false);
    }

    /**
     * Decodes the second half slot (block 2) of a TCH/S time slot where the first half slot (block 1) was stolen
     * for signalling.
     *
     * @param codec carried in the slot
     * @param softBits 216 type-4 soft bits for block 2
     * @return decoded frames, where the stolen frames are flagged as bad
     */
    public static Result decodeStolenSlot(Codec codec, int[] softBits)
    {
        if(softBits == null || softBits.length < BLOCK_BITS)
        {
            throw new IllegalArgumentException("Block 2 requires " + BLOCK_BITS + " soft bits");
        }

        return decode(codec, softBits, true);
    }

    /**
     * Channel_Decoding
     */
    private static Result decode(Codec codec, int[] softBits, boolean stolen)
    {
        Configuration c = codec.mConfiguration;
        int[] coded = new int[BLOCK_BITS * 2];

        if(stolen)
        {
            deinterleaveSignalling(softBits, coded);
        }
        else
        {
            deinterleaveSpeech(softBits, coded);
        }

        int[] decoded = new int[750];
        int[] codedInput = stolen ? java.util.Arrays.copyOf(coded, BLOCK_BITS) : coded;
        rcpcDecoding(c, stolen, codedInput, decoded);
        boolean crcFail = isBadFrame(c, stolen, decoded);
        untransformClass0(c, stolen, decoded);
        int bitErrors = countBitErrors(c, stolen, codedInput, decoded);

        int[] output = new int[c.framesPerSlot * c.frameLength];
        boolean[] bad = new boolean[c.framesPerSlot];

        if(!stolen)
        {
            unbuildSensitivityClasses(c, false, decoded, output, 0);
            java.util.Arrays.fill(bad, crcFail);
        }
        else if(codec == Codec.ACELP)
        {
            //Block 2 carries the second frame
            unbuildSensitivityClasses(c, true, decoded, output, c.frameLength);
            bad[0] = true;
            bad[1] = crcFail;
        }
        else
        {
            //Block 2 carries the first two frames
            unbuildSensitivityClasses(c, true, decoded, output, 0);
            bad[0] = crcFail;
            bad[1] = crcFail;
            bad[2] = true;
        }

        int[][] frames = new int[c.framesPerSlot][];

        for(int frame = 0; frame < c.framesPerSlot; frame++)
        {
            frames[frame] = java.util.Arrays.copyOfRange(output, frame * c.frameLength, (frame + 1) * c.frameLength);
        }

        return new Result(frames, bad, bitErrors, !crcFail);
    }

    /**
     * Combination: parity of the bits of a that are selected by the generator polynomial b, as -1 (even) or 1 (odd).
     */
    private static int combination(int a, int b)
    {
        return (Integer.bitCount(a & b & ((1 << K) - 1)) & 1) == 1 ? 1 : -1;
    }

    /**
     * Desinterleaving_Signalling: block de-interleaving of block 2 (K = 216, a = 101)
     */
    private static void deinterleaveSignalling(int[] input, int[] output)
    {
        for(int i = 0; i < BLOCK_BITS; i++)
        {
            int k = (101 * (i + 1)) % BLOCK_BITS;
            output[i] = input[k];
        }
    }

    /**
     * Desinterleaving_Speech: 24 x 18 matrix de-interleaving of the slot
     */
    private static void deinterleaveSpeech(int[] input, int[] output)
    {
        for(int column = 0; column < COLUMNS; column++)
        {
            for(int line = 0; line < LINES; line++)
            {
                output[line * COLUMNS + column] = input[column * LINES + line];
            }
        }
    }

    private static int saturate(int value)
    {
        return Math.max(-32768, Math.min(32767, value));
    }

    /**
     * Received symbol value for a soft input bit, or 0 when the coded bit is punctured
     */
    private static int received(int soft)
    {
        return saturate(-saturate(saturate(soft * 2) - 1));
    }

    /**
     * Rcpc_Decoding: Viterbi decoding of classes 1 and 2 with a decoding delay of 30 bits, followed by block
     * decoding of the final bits from the known zero end state.  Class 0 is copied unchanged.
     */
    private static void rcpcDecoding(Configuration c, boolean stolen, int[] input, int[] output)
    {
        int sizeClass0 = stolen ? c.fsN0Total : c.n0Total;
        int sizeClass1 = stolen ? c.fsN1Total : c.n1Total;
        int sizeClass2 = stolen ? c.fsN2Total : c.n2Total;
        int sizeCodedClass1 = stolen ? c.fsN1Coded : c.n1Coded;
        int sizeCodedClass2 = stolen ? c.fsN2Coded : c.n2Coded;
        int sizeErrorControl = stolen ? FS_CRC_SIZE : CRC_SIZE;
        short[] a1 = stolen ? c.fsA1 : c.a1;
        short[] a2 = stolen ? c.fsA2 : c.a2;

        System.arraycopy(input, 0, output, 0, sizeClass0);

        int[] score = new int[STATES];
        int[] exScore = new int[STATES];
        int[][] bestPrevious = new int[STATES][DECODING_DELAY];
        int[] rx = new int[3];
        int decodedBits = 0;
        int step = -1;
        int stepBis = -1;
        boolean decoderReady = false;
        int best = 0;

        score[0] = 0;

        for(int j = 1; j < STATES; j++)
        {
            score[j] = -16000;
        }

        int lastStep = sizeClass1 + sizeClass2 + sizeErrorControl + (K - 1) - 1;

        for(int pass = 1; pass <= 2; pass++)
        {
            short[] puncture = pass == 1 ? a1 : a2;
            int base = pass == 1 ? sizeClass0 : sizeClass0 + sizeCodedClass1;
            int codedSize = pass == 1 ? sizeCodedClass1 : sizeCodedClass2;
            int indexPuncturing = 0;

            for(int index = 0; index < codedSize; )
            {
                for(int r = 0; r < 3; r++)
                {
                    if(puncture[indexPuncturing + r * PERIOD] != 0)
                    {
                        rx[r] = received(input[base + index]);
                        index++;
                    }
                    else
                    {
                        rx[r] = 0;
                    }
                }

                indexPuncturing++;

                if(indexPuncturing == PERIOD)
                {
                    indexPuncturing = 0;
                }

                step++;
                stepBis++;

                if(step == DECODING_DELAY)
                {
                    step = 0;
                }

                int maximum = -32768;
                System.arraycopy(score, 0, exScore, 0, STATES);

                for(int arrivalSym = STATES / 2; arrivalSym < STATES; arrivalSym++)
                {
                    for(int half = 0; half < 2; half++)
                    {
                        int arrival = half == 0 ? arrivalSym : arrivalSym - STATES / 2;
                        int chosenScore = 0;
                        int chosenLsb = 0;

                        for(int lsb = 0; lsb <= 1; lsb++)
                        {
                            int essai = exScore[PREVIOUS[arrival][lsb]];
                            essai = saturate(essai + (T1[arrival][lsb] > 0 ? rx[0] : -rx[0]));
                            essai = saturate(essai + (T2[arrival][lsb] > 0 ? rx[1] : -rx[1]));
                            essai = saturate(essai + (T3[arrival][lsb] > 0 ? rx[2] : -rx[2]));

                            if(lsb == 0 || saturate(essai - chosenScore) > 0)
                            {
                                chosenScore = essai;
                                chosenLsb = lsb;
                            }
                        }

                        score[arrival] = chosenScore;
                        bestPrevious[arrival][step] = PREVIOUS[arrival][chosenLsb];

                        if(saturate(chosenScore - maximum) > 0)
                        {
                            best = arrival;
                            maximum = chosenScore;
                        }
                    }
                }

                for(int j = 0; j < STATES; j++)
                {
                    score[j] = saturate(score[j] - maximum);
                }

                if(pass == 2 && stepBis == lastStep)
                {
                    //Block decoding of the final bits from the zero end state
                    best = 0;
                    int pointerBis = stepBis;
                    int pointer = step;

                    for(int j = 1; j <= DECODING_DELAY; j++)
                    {
                        output[sizeClass0 + pointerBis] = best >> 3;
                        best = bestPrevious[best][pointer];
                        pointerBis--;
                        pointer--;

                        if(pointer < 0)
                        {
                            pointer = DECODING_DELAY - 1;
                        }
                    }

                    return;
                }

                if(pass == 1 ? step == DECODING_DELAY - 1 : stepBis >= DECODING_DELAY - 1)
                {
                    decoderReady = true;
                }

                if(decoderReady)
                {
                    int pointer = step;

                    for(int j = 1; j <= DECODING_DELAY - 1; j++)
                    {
                        best = bestPrevious[best][pointer];
                        pointer--;

                        if(pointer < 0)
                        {
                            pointer = DECODING_DELAY - 1;
                        }
                    }

                    output[sizeClass0 + decodedBits] = best >> 3;
                    decodedBits++;
                }
            }
        }
    }

    /**
     * Bfi: CRC check of the class 2 bits
     *
     * @return true if the CRC check fails
     */
    private static boolean isBadFrame(Configuration c, boolean stolen, int[] frame)
    {
        int start = stolen ? c.fsN0Total + c.fsN1Total : c.n0Total + c.n1Total;
        int crcStart = start + (stolen ? c.fsN2Total : c.n2Total);
        short[][] tables = stolen ? c.fsCrcTables : c.crcTables;
        boolean bad = false;

        for(int bit = 0; bit < tables.length; bit++)
        {
            int temp = 0;

            for(short position : tables[bit])
            {
                temp += frame[start + position - 1];
            }

            if((temp & 1) != frame[crcStart + bit])
            {
                bad = true;
            }
        }

        return bad;
    }

    /**
     * Untransform_Class_0: hard decision of the unprotected class 0 soft bits
     */
    private static void untransformClass0(Configuration c, boolean stolen, int[] frame)
    {
        int size = stolen ? c.fsN0Total : c.n0Total;

        for(int i = 0; i < size; i++)
        {
            frame[i] = frame[i] >= 0 ? 0 : 1;
        }
    }

    /**
     * Re-encodes the decoded class 1 and 2 bits (with the CRC and tail bits) and counts the differences from the
     * hard decisions of the received coded bits.
     */
    private static int countBitErrors(Configuration c, boolean stolen, int[] input, int[] decoded)
    {
        int sizeClass0 = stolen ? c.fsN0Total : c.n0Total;
        int sizeClass1 = stolen ? c.fsN1Total : c.n1Total;
        int sizeClass2 = (stolen ? c.fsN2Total : c.n2Total) + (stolen ? FS_CRC_SIZE : CRC_SIZE) + (K - 1);
        short[] a1 = stolen ? c.fsA1 : c.a1;
        short[] a2 = stolen ? c.fsA2 : c.a2;
        int state = 0;
        int position = sizeClass0;
        int errors = 0;

        for(int pass = 1; pass <= 2; pass++)
        {
            short[] puncture = pass == 1 ? a1 : a2;
            int start = pass == 1 ? 0 : sizeClass1;
            int count = pass == 1 ? sizeClass1 : sizeClass2;
            int indexPuncturing = 0;

            for(int x = 0; x < count; x++)
            {
                int bit = start + x < sizeClass1 + sizeClass2 - (K - 1) ? decoded[sizeClass0 + start + x] : 0;
                int involved = (bit << (K - 1)) | state;
                int[] coded = {Integer.bitCount(involved & G1) & 1, Integer.bitCount(involved & G2) & 1,
                    Integer.bitCount(involved & G3) & 1};
                state = involved >> 1;

                for(int r = 0; r < 3; r++)
                {
                    if(puncture[indexPuncturing + r * PERIOD] != 0)
                    {
                        int received = input[position++] < 0 ? 1 : 0;

                        if(received != coded[r])
                        {
                            errors++;
                        }
                    }
                }

                indexPuncturing++;

                if(indexPuncturing == PERIOD)
                {
                    indexPuncturing = 0;
                }
            }
        }

        return errors;
    }

    /**
     * Unbuild_Sensitivity_Classes: reorders the class 0, 1 and 2 bits into the speech frames
     */
    private static void unbuildSensitivityClasses(Configuration c, boolean stolen, int[] input, int[] output,
                                                  int outputOffset)
    {
        int length = c.frameLength;

        if(!stolen)
        {
            int frames = c.framesPerSlot;

            for(int i = 0; i < c.tab0.length; i++)
            {
                for(int j = 0; j < frames; j++)
                {
                    output[outputOffset + j * length + c.tab0[i] - 1] = input[frames * i + j];
                }
            }

            for(int i = 0; i < c.tab1.length; i++)
            {
                for(int j = 0; j < frames; j++)
                {
                    output[outputOffset + j * length + c.tab1[i] - 1] = input[c.n0Total + frames * i + j];
                }
            }

            for(int i = 0; i < c.tab2.length; i++)
            {
                for(int j = 0; j < frames; j++)
                {
                    output[outputOffset + j * length + c.tab2[i] - 1] = input[c.n0Total + c.n1Total + frames * i + j];
                }
            }

            return;
        }

        int frames = c.fsFramesPerSlot;
        int k = 0;

        for(int cls = 0; cls < 3; cls++)
        {
            short[][] tables = cls == 0 ? c.fsTab0 : (cls == 1 ? c.fsTab1 : c.fsTab2);
            short[] sizes = cls == 0 ? c.fsN0 : (cls == 1 ? c.fsN1 : c.fsN2);
            int[] m = new int[frames];

            for(int i = 0; i < sizes[0]; i++)
            {
                for(int j = 0; j < frames; j++)
                {
                    if(j == 0)
                    {
                        output[outputOffset + tables[0][i] - 1] = input[k++];
                    }
                    else if(m[j] < sizes[j] && tables[j][m[j]] == tables[0][i])
                    {
                        output[outputOffset + j * length + tables[j][m[j]++] - 1] = input[k++];
                    }
                }
            }
        }

        k = 0;

        for(int j = 1; j < frames; j++)
        {
            for(int i = 0; i < c.fsFixedBitTab[j].length; i++)
            {
                output[outputOffset + j * length + c.fsFixedBitTab[j][i] - 1] = c.fsFixedBitList[k++];
            }
        }
    }

    /**
     * Channel coding parameters for a codec (init_params of the reference code)
     */
    private static final class Configuration
    {
        final int framesPerSlot;
        final int frameLength;
        final int n0Total;
        final int n1Total;
        final int n2Total;
        final int n1Coded;
        final int n2Coded;
        final short[] tab0;
        final short[] tab1;
        final short[] tab2;
        final short[] a1;
        final short[] a2;
        final short[][] crcTables;
        final int fsFramesPerSlot;
        final short[] fsN0;
        final short[] fsN1;
        final short[] fsN2;
        final int fsN0Total;
        final int fsN1Total;
        final int fsN2Total;
        final int fsN1Coded;
        final int fsN2Coded;
        final short[][] fsTab0;
        final short[][] fsTab1;
        final short[][] fsTab2;
        final short[] fsA1;
        final short[] fsA2;
        final short[][] fsCrcTables;
        final short[][] fsFixedBitTab;
        final short[] fsFixedBitList;

        Configuration(int framesPerSlot, int frameLength, int n0, int n1, int n2, int n1Coded, int n2Coded,
                      short[] tab0, short[] tab1, short[] tab2, short[] a1, short[] a2, short[][] crcTables,
                      int fsFramesPerSlot, short[] fsN0, short[] fsN1, short[] fsN2, int fsN1Coded, int fsN2Coded,
                      short[][] fsTab0, short[][] fsTab1, short[][] fsTab2, short[] fsA1, short[] fsA2,
                      short[][] fsCrcTables, short[][] fsFixedBitTab, short[] fsFixedBitList)
        {
            this.framesPerSlot = framesPerSlot;
            this.frameLength = frameLength;
            this.n0Total = n0 * framesPerSlot;
            this.n1Total = n1 * framesPerSlot;
            this.n2Total = n2 * framesPerSlot;
            this.n1Coded = n1Coded;
            this.n2Coded = n2Coded;
            this.tab0 = tab0;
            this.tab1 = tab1;
            this.tab2 = tab2;
            this.a1 = a1;
            this.a2 = a2;
            this.crcTables = crcTables;
            this.fsFramesPerSlot = fsFramesPerSlot;
            this.fsN0 = fsN0;
            this.fsN1 = fsN1;
            this.fsN2 = fsN2;
            this.fsN0Total = sum(fsN0);
            this.fsN1Total = sum(fsN1);
            this.fsN2Total = sum(fsN2);
            this.fsN1Coded = fsN1Coded;
            this.fsN2Coded = fsN2Coded;
            this.fsTab0 = fsTab0;
            this.fsTab1 = fsTab1;
            this.fsTab2 = fsTab2;
            this.fsA1 = fsA1;
            this.fsA2 = fsA2;
            this.fsCrcTables = fsCrcTables;
            this.fsFixedBitTab = fsFixedBitTab;
            this.fsFixedBitList = fsFixedBitList;
        }

        private static int sum(short[] values)
        {
            int sum = 0;

            for(short value : values)
            {
                sum += value;
            }

            return sum;
        }
    }
}
