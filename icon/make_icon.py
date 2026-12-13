import random
import subprocess
import os

S = 512
random.seed(20261210)

out = []


def rect(x, y, w, h, fill, opacity=None, rx=None):
    a = f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{fill}"'
    if rx is not None:
        a += f' rx="{rx}"'
    if opacity is not None:
        a += f' opacity="{opacity}"'
    out.append(a + '/>')


# ---- background: rock fills everything, lava is drawn on top with an uneven bottom edge
out.append('<defs>')
out.append('<linearGradient id="lava" x1="0" y1="0" x2="0" y2="1">')
out.append('<stop offset="0%" stop-color="#FF9B2F"/>')
out.append('<stop offset="55%" stop-color="#F2650F"/>')
out.append('<stop offset="100%" stop-color="#C93805"/>')
out.append('</linearGradient>')
out.append('<linearGradient id="rock" x1="0" y1="0" x2="0" y2="1">')
out.append('<stop offset="0%" stop-color="#4E4E59"/>')
out.append('<stop offset="60%" stop-color="#3B3B44"/>')
out.append('<stop offset="100%" stop-color="#2B2B33"/>')
out.append('</linearGradient>')
out.append('<clipPath id="round"><rect x="0" y="0" width="512" height="512" rx="86"/></clipPath>')
out.append('</defs>')

out.append('<g clip-path="url(#round)">')
rect(0, 0, S, S, 'url(#rock)')

# ---- stepped lava bottom edge, like a rocky terrain silhouette
xs = []
x = 0
while x < S:
    xs.append(x)
    x += random.choice([16, 24, 24, 32, 32, 40])
xs.append(S)

y = random.randint(136, 150)
path = [f'M 0 {y}']
prev = y
for x in xs[1:]:
    ny = max(118, min(172, prev + random.choice([-18, -10, -5, 0, 5, 10, 18])))
    path.append(f'H {x}')
    path.append(f'V {ny}')
    prev = ny
path.append(f'L {S} 0 L 0 0 Z')
out.append(f'<path d="{" ".join(path)}" fill="url(#lava)"/>')

# ---- blocky lava texture
for _ in range(20):
    bx = random.randrange(0, S, 8)
    by = random.randrange(0, 140, 8)
    bs = random.choice([16, 16, 24, 32])
    shade = random.choice(['#FFB35C', '#D94E08', '#FF7A17', '#B23403'])
    rect(bx, by, bs, bs, shade, opacity=random.choice([0.4, 0.5, 0.6, 0.7]))

# ---- blocky rock texture
for _ in range(18):
    bx = random.randrange(0, S, 8)
    by = random.randrange(150, S - 8, 8)
    bs = random.choice([16, 24, 24, 32, 40])
    shade = random.choice(['#5A5A66', '#33333B', '#26262D', '#6A6A76'])
    rect(bx, by, bs, bs, shade, opacity=random.choice([0.35, 0.5, 0.65]))

# ---- yellow blocks scattered around
yellow_spots = [
    (58, 74, 16), (150, 44, 12), (246, 96, 20), (352, 58, 12),
    (440, 120, 16), (86, 176, 12), (198, 196, 16), (300, 160, 12),
    (420, 196, 20), (60, 300, 12), (452, 320, 12), (96, 452, 16),
    (392, 452, 12), (250, 470, 12),
]
for (cx, cy, cs) in yellow_spots:
    if 30 <= cx <= 480 and 215 <= cy <= 425:
        continue
    rect(cx, cy, cs, cs, '#FFD23F')
    rect(cx, cy, cs, max(3, cs // 4), '#FFE894', opacity=0.9)

# ---- three bars: longest row (bar + count) is vertically centred, the others align left
PIX = 7
LABEL_COLOR = '#F4F4F4'

GLYPHS = {
    'x': ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    '1': ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    '3': ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    '5': ["11111", "10000", "10000", "11110", "00001", "00001", "11110"],
    '6': ["01110", "10000", "10000", "11110", "10001", "10001", "01110"],
}


def pixel_text_width(text):
    return len(text) * 5 * PIX + (len(text) - 1) * 7


def pixel_text(px, py, text):
    x = px
    for ch in text:
        rows = GLYPHS[ch]
        for ry, row in enumerate(rows):
            for rx, bit in enumerate(row):
                if bit == '1':
                    rect(x + rx * PIX, py + ry * PIX, PIX, PIX, LABEL_COLOR)
        x += 5 * PIX + 7


BAR_H = 36
GAP = 26
LABEL_GAP = 16

bars = [
    (300, '#B26BFF', '#7A3FCC', 'x5'),
    (250, '#5FD75F', '#2E8F2E', 'x3'),
    (200, '#FF5B5B', '#B92E2E', 'x16'),
]

# left edge chosen so the longest row, count included, sits on the middle axis
longest_bar, _, _, longest_label = bars[0]
LEFT = (512 - (longest_bar + LABEL_GAP + pixel_text_width(longest_label))) // 2

# the longest row is the vertical centre, the rest stack below it
first_y = 512 // 2 - BAR_H // 2

for (index, (bw, top, edge, label)) in enumerate(bars):
    by = first_y + index * (BAR_H + GAP)
    rect(LEFT, by, bw, BAR_H, top)
    rect(LEFT, by + BAR_H - 7, bw, 7, edge)
    pixel_text(LEFT + bw + LABEL_GAP, by + (BAR_H - 7 * PIX) // 2, label)

out.append('</g>')

# ---- outer border
out.append('<rect x="0" y="0" width="512" height="512" rx="86" fill="none" stroke="#1B1B20" stroke-width="10"/>')

svg = ('<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">'
       + ''.join(out) + '</svg>')

here = os.path.dirname(os.path.abspath(__file__))
with open(os.path.join(here, 'icon.svg'), 'w', encoding='utf-8', newline='\n') as f:
    f.write(svg)

print('svg written', len(svg), 'bytes')
