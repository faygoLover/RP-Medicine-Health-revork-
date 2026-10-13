"""
Женский голос из мужских звуков (замечание 28: «женские — переделать имеющиеся»).

Раньше женский персонаж играл тот же звук быстрее (выше и короче) — получалось «мультяшно». Здесь тон и тембр
поднимаются по отдельности, длительность остаётся прежней:
  1) фазовый вокодер растягивает звук в PITCH раз, пересэмплирование сжимает обратно — тон выше в PITCH раз;
  2) огибающая спектра (тембр, форманты) каждого кадра ставится как у исходника, сдвинутая только в FORMANT раз.
Нужны numpy, scipy, soundfile (читает и пишет ogg).
"""
import numpy as np
import soundfile as sf
from scipy.signal import resample

PITCH = 1.5      # тон: мужской стон ~110–150 Гц → женский ~170–220 Гц
FORMANT = 1.17   # тембр: форманты женского голоса в среднем на 15–20 % выше
N_FFT = 1024
HOP = 256
LIFTER = 40      # сколько кепстральных коэффициентов держит огибающая


def _stft(x):
    win = np.hanning(N_FFT)
    pad = np.concatenate([np.zeros(N_FFT), x, np.zeros(N_FFT)])
    n = 1 + (len(pad) - N_FFT) // HOP
    frames = np.stack([pad[i * HOP:i * HOP + N_FFT] * win for i in range(n)])
    return np.fft.rfft(frames, axis=1)


def _istft(spec, length):
    win = np.hanning(N_FFT)
    frames = np.fft.irfft(spec, n=N_FFT, axis=1)
    out = np.zeros(HOP * (len(frames) - 1) + N_FFT)
    norm = np.zeros_like(out)
    for i, f in enumerate(frames):
        out[i * HOP:i * HOP + N_FFT] += f * win
        norm[i * HOP:i * HOP + N_FFT] += win * win
    out /= np.maximum(norm, 1e-8)
    return out[N_FFT:N_FFT + length]


def _stretch(x, factor):
    """Фазовый вокодер: длиннее в factor раз, тон тот же."""
    spec = _stft(x)
    steps = np.arange(0, len(spec) - 1, 1.0 / factor)
    omega = 2 * np.pi * HOP * np.arange(spec.shape[1]) / N_FFT
    phase = np.angle(spec[0])
    out = np.zeros((len(steps), spec.shape[1]), dtype=complex)
    for k, t in enumerate(steps):
        i = int(t)
        frac = t - i
        a, b = spec[i], spec[i + 1]
        mag = (1 - frac) * np.abs(a) + frac * np.abs(b)
        out[k] = mag * np.exp(1j * phase)
        dphi = np.angle(b) - np.angle(a) - omega
        dphi -= 2 * np.pi * np.round(dphi / (2 * np.pi))
        phase += omega + dphi
    return _istft(out, int(len(x) * factor))


def _envelope(mag):
    """Огибающая спектра кадров (кепстральное сглаживание)."""
    cep = np.fft.irfft(np.log(np.maximum(mag, 1e-9)), axis=1)
    cep[:, LIFTER:-LIFTER] = 0
    return np.exp(np.fft.rfft(cep, axis=1).real)


def _female_mono(x):
    n = len(x)
    shifted = resample(_stretch(x, PITCH), n)          # тон и тембр выше в PITCH раз
    sx, sy = _stft(x), _stft(shifted)
    m = min(len(sx), len(sy))
    sx, sy = sx[:m], sy[:m]
    ex, ey = _envelope(np.abs(sx)), _envelope(np.abs(sy))
    bins = np.arange(sx.shape[1])
    # Нужная огибающая: исходная, растянутая по частоте только в FORMANT раз.
    target = np.stack([np.interp(bins / FORMANT, bins, row) for row in ex])
    gain = np.clip(target / np.maximum(ey, 1e-9), 0, 8)
    y = _istft(sy * gain, n)
    peak_in, peak_out = np.max(np.abs(x)), np.max(np.abs(y))
    return y * (peak_in / peak_out if peak_out > 0 else 1)


def make(src, dst):
    data, rate = sf.read(src, always_2d=True)
    # В моно: стерео-звуки Minecraft не затухают с расстоянием, а стоны слышат окружающие.
    out = _female_mono(data.mean(axis=1))
    sf.write(dst, np.clip(out, -1, 1), rate, format="OGG", subtype="VORBIS")


if __name__ == "__main__":
    import sys
    make(sys.argv[1], sys.argv[2])
