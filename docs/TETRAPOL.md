# Experimental TETRAPOL speech decoding

The V3 codec name is `TETRAPOL`. It decodes one clear 6 kbit/s RP-CELP speech segment into 160
normalized mono samples at 8 kHz (20 ms). Use one instance per call. The log area ratio (LAR)
tables and parts of the bit layout are estimates. Speech quality on a real radio remains unverified.

## Input

```java
IAudioCodecV3 codec = new JMBEAudioLibraryV3().getAudioConverterV3("TETRAPOL");
float[] samples = codec.getAudio(payload); // One 15-byte segment
codec.reset(); // Between calls
```

When the host has a bad-frame indication, use the corrected-frame path instead.

```java
CorrectedTetrapolFrame frame = CorrectedTetrapolFrame.fromSpeechBits(payload, badFrame);
float[] samples = codec.getAudio(frame);
```

The host performs channel decoding and determines whether the call is clear. Supply bits v0 through
v119 in order, with v0 in the high bit of byte 0. The first 20 speech bits precede the remaining
100. Omit the associated signalling bits X and Y, discriminator, synchronization, CRC and parity.
The decoder cannot determine encryption status from a speech segment. A frame marked bad produces
20 ms of silence and clears the predictor state. The host supplies no corrected error count.

## Listening check

Use JDK 17 or later. From the repository root on Linux or macOS, run the following commands.
The example uses the [brmlab test tones](https://brmlab.cz/project/sdr/tetrapol/audio).
Only the text fixture is needed from the archive.

```sh
curl -fLsS https://jenda.hrach.eu/brm/rad/tetrapol-patch/transmit.tgz -o transmit.tgz
tar -xOf transmit.tgz transmit/voice_tones > voice_tones
export JMBE_TETRAPOL_TONES="$PWD/voice_tones"
./gradlew -PjmbeVersion=3.2.0-tetrapol :api:jar :codec:jar :codec:test --rerun-tasks
cp_jmbe="api/build/libs/jmbe-api-3.2.0-tetrapol.jar:codec/build/libs/jmbe-3.2.0-tetrapol.jar"
java -cp "$cp_jmbe" tools/tetrapol/DecodeTetrapol.java bits voice_tones tones.wav
```

The WAV tool accepts one call per input file and requires a new output path. Use `bits` for
one line of 120 binary digits per frame, optionally separated by an underscore after bit 20.
Use `packed` for consecutive 15-byte MSB-first frames. Use `kit-hex` for one 30-digit hex
value per line from [tetrapol-kit VOICE data](https://github.com/airphel/tetrapol-kit-2023/blob/09def9dcbc4c3778ab4a8813b6a0c7c48ae40910/lib/frame_json.c).
The latter reverses the bits within each byte because that exporter writes v0 in bit 0.

The SHA-256 of `voice_tones` is `2d9e0640a9f8aa572c0d5e167b06deeceeac9f57b36823d7c6388959db83a9de`.
It contains 790 frames (15.8 seconds). Start playback at low volume. The sequence includes
background noise and a noisy tail. The optional test checks seven steady sections at 250 Hz
intervals from 250 to 1750 Hz. Those frequencies were inferred from the pitch lags. The tones
also informed calibration, so this is a regression check. There is no reference PCM for this file.

## What is specified and what is inferred

* [PAS 0001-7 v1.0.3](https://www.criticalcommunications.airbus.com/sites/default/files/2024-10/17080916172323088_7v103.pdf)
  gives the 56/48/56 subframes, interpolation weights, segmented LAR transform, fractional pitch filters,
  gains and synthesis structure. Section 5.5 omits the ten quantizers. Section 5.20 describes bit
  ranking without giving the permutation. [PAS 0001-2 v3.0.0 section 6.1](https://www.criticalcommunications.airbus.com/sites/default/files/2024-10/16080916424711244_Radio_Air_Interface_v300.pdf)
  defines the speech segment boundary and channel protection.
* The starting points for the field positions were [tetrapol-kit voice notes](https://github.com/airphel/tetrapol-kit-2023/blob/09def9dcbc4c3778ab4a8813b6a0c7c48ae40910/doc/voice.txt)
  and [the experimental C++ decoder](https://github.com/Parnoud/tetrapol-rpcelp/blob/143617d17e70c36b03ba996e2a544db87f3bff30/rpcelp.cpp).
  The latter's first lag and first stochastic codeword ordering gave consistent pitch periods and
  padding patterns across the three subframes. Neither source supplies confirmed LAR tables.
* Table 1 describes a fixed pulse count. The observed code ranges suggest that partial grids
  can include a final pulse. For example, at length 56 and spacing 12, phases 0–7 fit five pulses
  each and phases 8–11 fit four. This gives 320 codes. The decoder enumerates phases in order,
  ignores low padding bits and suppresses the stochastic contribution of out-of-range codes.
* The synthesis lattice uses addition in its backward state update to invert equation 23.
  Equation 51 prints a minus sign in that update. The initial previous LAR vector is zero.
  For strongly resonant segments (second reflection coefficient above 0.95), pitch gain is
  limited to 0.98 to prevent sustained amplification. This is a decoder safeguard. The output
  is rounded and clipped to signed 13-bit PCM before normalization.

## Reproducing the estimated tables

[EstimatedLAR.java](../codec/src/main/java/jmbe/codec/tetrapol/EstimatedLAR.java) contains
32, 32, 16, 16, 16, 8, 8, 8, 8 and 8 levels (37 index bits). The offline estimator uses
the [Free Spoken Digit Dataset](https://github.com/Jakobovski/free-spoken-digit-dataset/tree/26eb9aaf76e81b692f806f9140c2d2777410d7a1)
by Zohar Jackson and contributors ([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).
Recordings 0–4 for each speaker and digit are held out. The remaining recordings yield 52,363
20 ms windows after a 300–3400 Hz bandpass and a per-file energy threshold 40 dB below peak.
The script computes autocorrelation, applies the Table 3 window, obtains reflection coefficients
by Levinson recursion and fits scalar Lloyd-Max levels in the segmented LAR domain.

For LAR1, the tone sequence gives modal indices 0, 3, 7, 11, 15, 17 and 20. The estimator
uses the LAR1 of ideal sinusoids at the inferred frequencies as anchors, interpolates between
them and tapers the correction to zero at index 31. LAR2 through LAR10 use the speech fit.
The small English digit corpus limits how well the estimates generalize.

```sh
# With NumPy and SciPy installed, pass the FSDD recordings directory.
python3 tools/tetrapol/estimate_lar.py /path/to/free-spoken-digit-dataset/recordings
```

The generator prints the Java array rows. Neither Python nor any recording is needed at runtime.
The next useful validation input is a clear, single-call TETRAPOL recording with the 15-byte
frames in order, frame erasure flags and, ideally, audio from a reference receiver.
