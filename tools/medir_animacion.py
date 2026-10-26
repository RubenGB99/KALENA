#!/usr/bin/env python3
"""
Mide una animación de portada en un vídeo, fotograma a fotograma (regla de Rubén, 24-oct:
«usa siempre ese programa y no hagas nada más a ojo»).

Busca la portada con una plantilla a varias escalas (OpenCV) y el asa de la tarjeta, y
escribe por fotograma: tiempo, x, y y ancho de la portada y la posición del asa. Con eso se
comparan dos vídeos (la referencia y Kalena) con números, no a ojo.

Uso:
  pip install opencv-python-headless numpy
  python3 tools/medir_animacion.py VIDEO.mp4 --ref-time 2.0 \
      --cover x0,y0,x1,y1 --handle x0,y0,x1,y1 [--from 0.6 --to 1.2] [--width 360]

  --ref-time   un momento con el reproductor abierto y quieto (de ahí salen las plantillas)
  --cover      la portada en ese momento, en píxeles del vídeo escalado a --width
  --handle     el asa de la tarjeta (o cualquier detalle fijo de su parte de arriba)
Los vídeos y fotogramas se quedan en una carpeta temporal; nada se sube al repositorio.
"""
import argparse, os, subprocess, tempfile
import cv2, numpy as np


def frames(video, width, workdir):
    # Each frame with its own time (pts): screen recordings are often of variable frame rate
    # (26-oct: BitChord's video, 90000/1), so an index over a rate gives wrong times.
    out = os.path.join(workdir, "f_%06d.png")
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", video, "-vf", f"scale={width}:-2",
                    "-fps_mode", "passthrough", out], check=True)
    times = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
                            "frame=pts_time", "-of", "csv=p=0", video], capture_output=True, text=True).stdout.split()
    times = [float(t.strip(",")) for t in times if t.strip(",")]
    files = sorted(f for f in os.listdir(workdir) if f.startswith("f_"))
    return [(times[i] if i < len(times) else float("nan"), os.path.join(workdir, f)) for i, f in enumerate(files)]


def main():
    a = argparse.ArgumentParser()
    a.add_argument("video")
    a.add_argument("--ref-time", type=float, required=True)
    a.add_argument("--cover", required=True)
    a.add_argument("--handle", required=True)
    a.add_argument("--from", dest="t0", type=float, default=0.0)
    a.add_argument("--to", dest="t1", type=float, default=1e9)
    a.add_argument("--width", type=int, default=360)
    o = a.parse_args()
    gray = lambda p: cv2.cvtColor(cv2.imread(p), cv2.COLOR_BGR2GRAY)
    with tempfile.TemporaryDirectory() as d:
        fs = frames(o.video, o.width, d)
        ref = gray(min(fs, key=lambda f: abs(f[0] - o.ref_time))[1])
        x0, y0, x1, y1 = map(int, o.cover.split(","))
        w = x1 - x0
        inset = int(w * 0.12)  # sin esquinas: valen redondas o cuadradas
        tpl = ref[y0 + inset:y1 - inset, x0 + inset:x1 - inset]
        hx0, hy0, hx1, hy1 = map(int, o.handle.split(","))
        handle = ref[hy0:hy1, hx0:hx1]
        print("t_s,cover_x,cover_y,cover_w,cover_conf,handle_y,handle_conf")
        for t, path in fs:
            if t < o.t0 or t > o.t1:
                continue
            im = gray(path)
            best = (-1.0, 1.0, (0, 0))
            for s in np.arange(0.08, 1.06, 0.01):
                tt = cv2.resize(tpl, None, fx=s, fy=s, interpolation=cv2.INTER_AREA)
                if tt.shape[0] < 6 or tt.shape[0] >= im.shape[0] or tt.shape[1] >= im.shape[1]:
                    continue
                _, mv, _, ml = cv2.minMaxLoc(cv2.matchTemplate(im, tt, cv2.TM_CCOEFF_NORMED))
                if mv > best[0]:
                    best = (mv, s, ml)
            mv, s, ml = best
            _, hv, _, hl = cv2.minMaxLoc(cv2.matchTemplate(im, handle, cv2.TM_CCOEFF_NORMED))
            print(f"{t:.4f},{ml[0] - inset * s:.1f},{ml[1] - inset * s:.1f},{w * s:.1f},{mv:.2f},{hl[1]},{hv:.2f}")


if __name__ == "__main__":
    main()
