# SPDX-License-Identifier: MPL-2.0
"""Generate the original Jump sound effects as mono PCM assets."""
from array import array
from math import exp, sin, tau
from pathlib import Path
import wave

RATE = 22050
OUTPUT = Path(__file__).resolve().parents[1] / "client/android/res/raw"


def tone(time, length, start, end, harmonic, decay):
    if time < 0 or time >= length:
        return 0.
    phase = tau * (start * time + (end - start) * time * time / (2 * length))
    envelope = min(1., time/.012, (length-time)/.018) * exp(-decay*time/length)
    return envelope * (sin(phase) + harmonic*sin(2.75*phase))


def render(name, length, notes):
    samples = array("h")
    phase = 0.
    for index in range(round(RATE * length)):
        time = index/RATE
        sample = sum(gain*tone(time-delay, *shape) for gain, delay, shape in notes)
        if name == "charge":
            # A single slide-whistle sweep, with a soft breath at each end.
            progress = time / length
            pitch = 285. * 3.85 ** (progress ** 1.16)
            phase += tau * pitch / RATE
            envelope = min(1., time/.042, (length-time)/.055)
            air = .96 + .04*sin(tau*5.4*time)
            sample = envelope * air * (.86*sin(phase) + .09*sin(2*phase) - .035*sin(3*phase))
        samples.append(round(11000*sample))
    with wave.open(str(OUTPUT / f"jump_sound_{name}.wav"), "wb") as file:
        file.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        file.writeframes(samples.tobytes())


render("charge", 1.30, [])
render("land", .18, [(.8, 0, (.18, 320, 145, .18, 4))])
render("center", .31, [(.85, 0, (.31, 740, 735, .34, 4.2))])
render("bonus", .23, [(.47, 0, (.15, 520, 520, .12, 3)), (.42, .08, (.15, 830, 830, .12, 3))])
render("fall", .31, [(.73, 0, (.31, 450, 98, .28, 1.6))])
render("end", .38, [(.65, 0, (.21, 224, 194, .33, 2.6)), (.72, .15, (.23, 156, 144, .29, 2.8))])
