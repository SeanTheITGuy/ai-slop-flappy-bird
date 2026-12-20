#!/usr/bin/env python3
"""Generate all art (PNG) and sound (WAV) assets for Flappy Bird clone.
Run: python3 tools/generate_assets.py
Outputs into app/src/main/res/{drawable,mipmap-*,raw}/
"""
import math, os, struct, wave, random
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app/src/main/res")
random.seed(42)

def save(img, *parts):
    p = os.path.join(RES, *parts); os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p); print(" ", p)

def ellipse(d, box, fill, outline=None, width=1):
    d.ellipse(box, fill=fill, outline=outline, width=width)

# ---------- Background: sky gradient + clouds + distant hills ----------
def make_background():
    W, H = 1080, 1920
    img = Image.new("RGB", (W, H))
    px = img.load()
    top, bot = (135, 206, 250), (255, 243, 176)  # sky blue -> warm horizon
    for y in range(H):
        t = y / H
        c = tuple(int(top[i] + (bot[i]-top[i])*t) for i in range(3))
        for x in range(W): px[x, y] = c
    d = ImageDraw.Draw(img, "RGBA")
    # sun
    d.ellipse([W-320, 140, W-80, 380], fill=(255, 236, 120, 255), outline=(255,200,60,255), width=6)
    d.ellipse([W-260, 200, W-140, 320], fill=(255, 250, 190, 255))
    # clouds (soft, drawn then blurred copy blended)
    cloud_layer = Image.new("RGBA", (W, H), (0,0,0,0))
    cd = ImageDraw.Draw(cloud_layer)
    for cx, cy, s in [(180,260,1.0),(520,180,0.7),(820,420,0.9),(300,560,0.6),(950,700,0.7)]:
        for dx, dy, r in [(-70,10,55),(0,-15,75),(70,10,55),(0,15,60)]:
            cd.ellipse([cx+dx*s-r*s, cy+dy*s-r*s, cx+dx*s+r*s, cy+dy*s+r*s], fill=(255,255,255,200))
    cloud_layer = cloud_layer.filter(ImageFilter.GaussianBlur(6))
    img.paste(Image.alpha_composite(img.convert("RGBA"), cloud_layer).convert("RGB"), (0,0))
    d = ImageDraw.Draw(img)
    # distant hills
    for base, col in [(1250, (140,200,120)), (1420, (110,180,100))]:
        pts = [(0, base)]
        for x in range(0, W+1, 90):
            pts.append((x, base - 90*math.sin(x/220.0 + base) - 40*math.sin(x/70.0)))
        pts.append((W, H)); pts.append((0, H))
        d.polygon(pts, fill=col)
    return img

# ---------- Ground strip (tileable) ----------
def make_ground():
    W, H = 512, 128
    img = Image.new("RGB", (W, H), (222, 184, 135))  # dirt
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W, 34], fill=(124, 200, 90))  # grass top
    d.rectangle([0, 34, W, 42], fill=(90, 160, 60))
    for x in range(0, W, 28):  # grass blades
        d.line([(x, 34), (x-4, 12)], fill=(90,160,60), width=4)
        d.line([(x+14, 34), (x+18, 16)], fill=(140,220,100), width=4)
    for _ in range(90):  # dirt speckles
        x, y = random.randrange(W), random.randrange(48, H)
        d.ellipse([x, y, x+random.randrange(3,9), y+random.randrange(2,6)], fill=(190,150,100))
    return img

# ---------- Bird frames (3 wing poses) ----------
def make_bird(frame):
    S = 256
    img = Image.new("RGBA", (S, S), (0,0,0,0))
    d = ImageDraw.Draw(img)
    cx, cy, r = 128, 128, 78
    # tail
    d.polygon([(62,120),(18,100),(28,142)], fill=(240,140,30), outline=(180,90,10), width=3)
    # body
    ellipse(d, [cx-r, cy-r, cx+r, cy+r], fill=(255, 200, 40), outline=(200,140,0), width=4)
    # belly
    ellipse(d, [cx-52, cy+8, cx+52, cy+72], fill=(255, 240, 180))
    # wing (position varies by frame)
    wy = {0: -18, 1: 0, 2: 18}[frame]
    d.polygon([(cx-58, cy+wy-28),(cx+6, cy+wy-38),(cx+22, cy+wy+6),(cx-40, cy+wy+22)], fill=(255,150,30), outline=(190,100,10), width=3)
    # eye
    ellipse(d, [cx+28, cy-38, cx+62, cy-4], fill=(255,255,255), outline=(60,60,60), width=3)
    ellipse(d, [cx+40, cy-30, cx+54, cy-16], fill=(30,30,30))
    ellipse(d, [cx+44, cy-27, cx+49, cy-22], fill=(255,255,255))
    # beak
    d.polygon([(cx+72, cy-8),(cx+118, cy+2),(cx+72, cy+14)], fill=(255,110,20), outline=(180,70,0), width=3)
    d.polygon([(cx+72, cy+14),(cx+104, cy+22),(cx+72, cy+28)], fill=(240,90,10))
    # cheek blush
    ellipse(d, [cx+8, cy+18, cx+38, cy+38], fill=(255,150,120,140))
    return img

# ---------- Pipes ----------
def make_pipe_top():
    W, H = 200, 640
    img = Image.new("RGBA", (W, H), (0,0,0,0)); d = ImageDraw.Draw(img)
    d.rectangle([0, 0, W, H-64], fill=(74, 168, 60), outline=(40,100,30), width=4)
    d.rectangle([18, 0, 52, H-64], fill=(140, 220, 110))  # highlight
    d.rectangle([0, H-64, W, H], fill=(74, 168, 60), outline=(40,100,30), width=4)
    d.rectangle([18, H-64, 52, H], fill=(140, 220, 110))
    return img

def make_pipe_bottom():
    W, H = 200, 640
    img = Image.new("RGBA", (W, H), (0,0,0,0)); d = ImageDraw.Draw(img)
    d.rectangle([0, 64, W, H], fill=(74, 168, 60), outline=(40,100,30), width=4)
    d.rectangle([18, 64, 52, H], fill=(140, 220, 110))
    d.rectangle([0, 0, W, 64], fill=(74, 168, 60), outline=(40,100,30), width=4)
    d.rectangle([18, 0, 52, 64], fill=(140, 220, 110))
    return img

# ---------- UI: medal, play button, game-over panel ----------
def make_medal():
    img = Image.new("RGBA", (256,256), (0,0,0,0)); d = ImageDraw.Draw(img)
    d.ellipse([28,28,228,228], fill=(255,215,0), outline=(180,130,0), width=8)
    d.ellipse([52,52,204,204], fill=(255,235,120), outline=(200,160,20), width=4)
    d.text((128,128), "★", fill=(180,130,0), anchor="mm")
    return img

def make_play_button():
    img = Image.new("RGBA", (512,256), (0,0,0,0)); d = ImageDraw.Draw(img)
    d.rounded_rectangle([8,8,504,248], radius=60, fill=(255,140,0), outline=(180,90,0), width=8)
    d.rounded_rectangle([24,24,488,232], radius=48, fill=(255,180,40))
    d.polygon([(200,70),(200,186),(360,128)], fill=(255,255,255), outline=(180,90,0), width=6)
    return img

def make_panel():
    img = Image.new("RGBA", (900, 700), (0,0,0,0)); d = ImageDraw.Draw(img)
    d.rounded_rectangle([8,8,892,692], radius=48, fill=(255,248,220), outline=(160,120,40), width=10)
    d.rounded_rectangle([28,28,872,672], radius=36, fill=(255,255,255))
    return img

# ---------- Launcher icons (adaptive: foreground + background) ----------
def make_icon(size, fg_only=False):
    img = Image.new("RGBA", (size, size), (0,0,0,0) if fg_only else (135,206,250))
    if not fg_only:
        d = ImageDraw.Draw(img)
        d.rectangle([0, int(size*0.82), size, size], fill=(124,200,90))
    bird = make_bird(1).resize((int(size*0.62), int(size*0.62)), Image.LANCZOS)
    img.alpha_composite(bird, (int(size*0.19), int(size*0.19)))
    return img

# ---------- Sounds (WAV, synthesized) ----------
def write_wav(path, samples, rate=22050):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", max(-32767, min(32767, int(s*32767)))) for s in samples))

def tone(freq, dur, rate=22050, vol=0.5, slide_to=None, decay=True):
    n = int(rate*dur); out = []
    for i in range(n):
        f = freq if slide_to is None else freq + (slide_to-freq)*(i/n)
        env = (1 - i/n)**1.5 if decay else 1.0
        out.append(vol*env*math.sin(2*math.pi*f*i/rate))
    return out

def make_sounds():
    write_wav(os.path.join(RES,"raw/flap.wav"), tone(500, 0.12, slide_to=900))
    write_wav(os.path.join(RES,"raw/point.wav"), tone(880, 0.08) + tone(1320, 0.14))
    write_wav(os.path.join(RES,"raw/hit.wav"), tone(160, 0.25, slide_to=60, vol=0.8))
    write_wav(os.path.join(RES,"raw/die.wav"), tone(600, 0.5, slide_to=120, vol=0.6))
    write_wav(os.path.join(RES,"raw/swoosh.wav"), [0.3*math.sin(2*math.pi*(200+800*i/len(range(1, int(22050*0.2))))*i/22050)*(1-i/4410) for i in range(4410)])

if __name__ == "__main__":
    print("Generating art...")
    save(make_background(), "drawable/bg.png")
    save(make_ground(), "drawable/ground.png")
    for i in range(3): save(make_bird(i), f"drawable/bird_{i}.png")
    save(make_pipe_top(), "drawable/pipe_top.png")
    save(make_pipe_bottom(), "drawable/pipe_bottom.png")
    save(make_medal(), "drawable/medal.png")
    save(make_play_button(), "drawable/btn_play.png")
    save(make_panel(), "drawable/panel.png")
    print("Generating icons...")
    for name, size in [("mipmap-mdpi",48),("mipmap-hdpi",72),("mipmap-xhdpi",96),("mipmap-xxhdpi",144),("mipmap-xxxhdpi",192)]:
        save(make_icon(size), name, "ic_launcher.png")
        save(make_icon(size), name, "ic_launcher_round.png")
    save(make_icon(432, fg_only=True), "mipmap-anydpi-v26", "ic_launcher_foreground.png")
    bg = Image.new("RGBA", (432,432), (135,206,250,255)); bg.save(os.path.join(RES,"mipmap-anydpi-v26/ic_launcher_background.png"))
    print("Generating sounds...")
    make_sounds()
    print("Done.")
