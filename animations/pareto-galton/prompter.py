"""
Burn a voiceover prompter into the rendered video.

Reads narration.srt and writes pareto_galton_prompter.mp4: the same video with a
strip along the bottom that shows the next line (grey), a 3-2-1 countdown (yellow),
and the line to read while its slot is running (white). Record the voiceover against
this file, then swap in the clean pareto_galton.mp4; both are the same length.

    uv run python prompter.py
"""
import os
import re
import subprocess
import tempfile

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "pareto_galton.mp4")
OUT = os.path.join(HERE, "pareto_galton_prompter.mp4")
W, H, STRIP = 1920, 1080, 330
FONT = "/System/Library/Fonts/HelveticaNeue.ttc"


def parse_srt(path):
    def secs(t):
        h, m, s = t.replace(",", ".").split(":")
        return int(h) * 3600 + int(m) * 60 + float(s)

    lines = []
    for block in open(path).read().strip().split("\n\n"):
        rows = block.strip().split("\n")
        a, b = (secs(x) for x in rows[1].split(" --> "))
        lines.append((int(rows[0]), a, b, " ".join(rows[2:]).strip()))
    return lines


def duration(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                         capture_output=True, text=True, check=True).stdout
    return float(out)


small = ImageFont.truetype(FONT, 28)
count_font = ImageFont.truetype(FONT, 120)


def fit(d, text, top):
    """Largest font size (42 down to 26) whose wrapped text fits the strip."""
    for size in range(42, 25, -2):
        font = ImageFont.truetype(FONT, size)
        words, rows, cur = text.split(), [], ""
        for w in words:
            trial = f"{cur} {w}".strip()
            if d.textlength(trial, font=font) > W - 280 and cur:
                rows.append(cur)
                cur = w
            else:
                cur = trial
        rows.append(cur)
        wrapped = "\n".join(rows)
        box = d.multiline_textbbox((60, top), wrapped, font=font, spacing=10)
        if box[3] <= STRIP - 16:
            break
    return wrapped, font


def card(label, label_color, text, text_color, count=None):
    img = Image.new("RGBA", (W, STRIP), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W, STRIP], fill=(0, 0, 0, 245))
    d.text((60, 22), label, font=small, fill=label_color)
    if text:
        wrapped, font = fit(d, text, 66)
        d.multiline_text((60, 66), wrapped, font=font, fill=text_color, spacing=10)
    if count is not None:
        d.text((W - 60, STRIP // 2), str(count), font=count_font, fill=(244, 197, 66, 255), anchor="rm")
    return img


def main():
    lines = parse_srt(os.path.join(HERE, "narration.srt"))
    total = duration(SRC)
    segs = []  # (image, seconds)
    t = 0.0
    for n, a, b, text in lines:
        gap = a - t
        pre = min(3.0, gap)
        if gap - pre > 0.05:
            segs.append((card(f"NEXT  #{n}", (150, 155, 165, 255), text, (150, 155, 165, 255)), gap - pre))
        # countdown: whole seconds down to the line start
        k = pre
        while k > 0.01:
            step = k - (int(k - 1e-6) if k > 1 else 0)
            segs.append((card(f"GET READY  #{n}", (244, 197, 66, 255), text, (244, 197, 66, 255), count=int(-(-k // 1))), step))
            k -= step
        segs.append((card(f"●  #{n}   speak now   ({b - a:.1f} s slot)", (252, 98, 85, 255), text, (255, 255, 255, 255)), b - a))
        t = b
    if total - t > 0.05:
        segs.append((card("END OF ANIMATION", (150, 155, 165, 255), "", None), total - t))

    with tempfile.TemporaryDirectory() as tmp:
        listing = os.path.join(tmp, "list.txt")
        with open(listing, "w") as f:
            for i, (img, secs) in enumerate(segs):
                p = os.path.join(tmp, f"{i:04}.png")
                img.save(p)
                f.write(f"file '{p}'\nduration {secs:.3f}\n")
            f.write(f"file '{p}'\n")  # the concat demuxer needs the last file repeated
        subprocess.run([
            "ffmpeg", "-v", "error", "-y", "-i", SRC, "-f", "concat", "-safe", "0", "-i", listing,
            "-filter_complex", f"[1:v]fps=30,format=rgba[s];[0:v][s]overlay=0:{H - STRIP}:eof_action=repeat[v]",
            "-map", "[v]", "-t", f"{total:.3f}", "-c:v", "libx264", "-preset", "veryfast", "-crf", "22",
            "-pix_fmt", "yuv420p", OUT,
        ], check=True)
    print(f"wrote {OUT} ({total:.1f} s, {len(lines)} lines)")


if __name__ == "__main__":
    main()
