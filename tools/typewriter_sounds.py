#!/usr/bin/env python3
# Copyright (C) 2026 Shyam James
# Licensed under the Apache License, Version 2.0
"""Cuts the sounds of the Typewriter themes out of a recording of a real typewriter. Needs ffmpeg.

The recording is "Typewriter" (Erika 5, built in 1940) by Konrad Gutkowski / Work With Sounds,
licensed under CC BY 4.0: https://commons.wikimedia.org/wiki/File:WWS_Typewriter.ogg

Usage: tools/typewriter_sounds.py WWS_Typewriter.ogg app/src/main/res/raw
"""
import array, os, subprocess, sys, tempfile, wave

RATE = 44100
# Name: (peak level, [(start in the recording, length, start in the sound, gain)]), in seconds.
SOUNDS = {
    # The type hits the paper. Clean single strikes without another key around them.
    'typewriter_key_1': (.92, [(16.40, .15, 0, 1)]),
    'typewriter_key_2': (.92, [(16.765, .15, 0, 1)]),
    'typewriter_key_3': (.92, [(1.095, .15, 0, 1)]),
    'typewriter_key_4': (.92, [(17.91, .15, 0, 1)]),
    'typewriter_key_5': (.92, [(6.69, .15, 0, 1)]),
    'typewriter_key_6': (.92, [(17.25, .15, 0, 1)]),
    # The type falls back when the key is released.
    'typewriter_release_1': (.32, [(16.965, .15, 0, 1)]),
    'typewriter_release_2': (.32, [(17.425, .17, 0, 1)]),
    'typewriter_release_3': (.32, [(18.095, .17, 0, 1)]),
    # The spacebar only moves the carriage, no type is involved.
    'typewriter_space': (.60, [(6.115, .16, 0, 1)]),
    'typewriter_delete': (.50, [(6.488, .18, 0, 1)]),
    'typewriter_shift': (.50, [(21.545, .24, 0, 1)]),
    # Bell at the end of the line, carriage return, and the carriage hits the stop.
    'typewriter_enter': (.45, [(18.44, .30, 0, .45), (20.80, .36, .10, .9), (21.545, .32, .45, 1)]),
}


def main(source, out):
    pcm = subprocess.run(['ffmpeg', '-v', 'error', '-i', source, '-af', 'highpass=f=70', '-ac', '1',
                          '-ar', str(RATE), '-f', 's16le', '-'], capture_output=True, check=True)
    data = array.array('h', pcm.stdout)
    for name, (peak, parts) in SOUNDS.items():
        mix = [0.0] * int(RATE * max(at + length for _, length, at, _ in parts))
        for start, length, at, gain in parts:
            cut = data[int(start * RATE):int((start + length) * RATE)]
            if len(parts) == 1:
                # Start right at the attack, so that the sound follows the finger immediately.
                top = max(map(abs, cut[:int(.06 * RATE)]))
                attack = next(i for i, v in enumerate(cut) if abs(v) > top * .12)
                skip = max(0, attack - int(.0015 * RATE))
                cut = cut[skip:]
            fade_in, fade_out = int(.001 * RATE), int(len(cut) * .4)
            if at > 0:
                fade_in = int(.015 * RATE)
            for i, v in enumerate(cut):
                fade = min(1, i / fade_in, (len(cut) - i) / fade_out)
                mix[int(at * RATE) + i] += v * gain * fade
            if len(parts) == 1:
                mix = mix[:len(cut)]
        top = max(map(abs, mix))
        samples = array.array('h', (int(v / top * peak * 32767) for v in mix))
        with tempfile.NamedTemporaryFile(suffix='.wav') as tmp:
            with wave.open(tmp.name, 'wb') as f:
                f.setnchannels(1)
                f.setsampwidth(2)
                f.setframerate(RATE)
                f.writeframes(samples.tobytes())
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', tmp.name, '-map_metadata', '-1',
                            '-c:a', 'libvorbis', '-q:a', '6', os.path.join(out, name + '.ogg')],
                           check=True)


if __name__ == '__main__':
    main(*sys.argv[1:])
