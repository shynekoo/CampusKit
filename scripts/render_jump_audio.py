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
            pitch = 310. * 2.85 ** (progress ** 1.10)
            phase += tau * pitch / RATE
            envelope = min(1., time/.048, (length-time)/.105)
            air = .99 + .01*sin(tau*4.4*time)
            sample = envelope * air * (.88*sin(phase) + .060*sin(2*phase) - .025*sin(3*phase))
        elif name == "robot_charge":
            # Six soft electrical pulses rise through a compact chord.
            step = min(5, int(time/.18))
            local = time - .18*step
            pitch = (224, 266, 299, 335, 399, 448)[step]
            phase += tau*pitch/RATE
            envelope = min(1., local/.015, (.18-local)/.029) * exp(-2.4*local)
            modulator = .50*sin(2*phase)
            hum = .63*sin(phase + modulator) + .17*sin(3*phase)
            light = .10*sin(phase*4.0) * exp(-18*local)
            sample = envelope * (hum + light)
        samples.append(round(11000*sample))
    with wave.open(str(OUTPUT / f"jump_sound_{name}.wav"), "wb") as file:
        file.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        file.writeframes(samples.tobytes())


render("charge", 1.30, [])
render("robot_charge", 1.08, [])
render("land", .18, [(.8, 0, (.18, 320, 145, .18, 4))])
render("center", .31, [(.85, 0, (.31, 740, 735, .34, 4.2))])
render("bonus", .23, [(.47, 0, (.15, 520, 520, .12, 3)), (.42, .08, (.15, 830, 830, .12, 3))])
render("fall", .31, [(.73, 0, (.31, 450, 98, .28, 1.6))])
render("end", .38, [(.65, 0, (.21, 224, 194, .33, 2.6)), (.72, .15, (.23, 156, 144, .29, 2.8))])
