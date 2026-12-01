#!/usr/bin/env python3
"""Generates RYDNEX / RYDNEX LINK brand SVGs.

Shapes are kept as simple M/L/C/Z paths in absolute coordinates (cap height
100, y down) with any italic baked into the points, so the same path strings
can later be pasted into Android vector drawables (which cannot skew)."""
import math
import os

OUT = os.path.dirname(os.path.abspath(__file__))

RED = '#E10600'
ONYX = '#0B0B0F'
TITANIUM = '#6B717A'
WHITE = '#FFFFFF'


def xform(shape, fn):
  return [[(op[0],) + tuple(fn(*pt) for pt in op[1:]) for op in sub] for sub in shape]


def d_of(shape):
  parts = []
  for sub in shape:
    for op in sub:
      parts.append(op[0] + ' '.join(f'{x:.2f},{y:.2f}' for x, y in op[1:]))
    parts.append('Z')
  return ' '.join(parts)


def poly(*pts):
  return [('M', pts[0])] + [('L', p) for p in pts[1:]]


# --- The R mark, following the reference's construction:
# white = pointed top band + round bowl + open counter + wide leg,
# red = a ~45 deg slash under the counter with speed blades to its left.
MARK_WHITE = [[
  ('M', (20, 0)), ('L', (170, 0)),
  ('C', (191, 0), (206, 13), (206, 31)), ('C', (206, 49), (191, 63), (170, 63)),
  ('L', (142, 63)), ('L', (188, 100)), ('L', (134, 100)), ('L', (86, 63)), ('L', (108, 37)),
  ('L', (150, 37)), ('C', (159, 37), (165, 34), (165, 30)), ('C', (165, 26), (159, 23), (150, 23)),
  ('L', (50, 23)),
]]
MARK_SLASH = [poly((0, 100), (40, 100), (92, 37), (60, 37))]
MARK_BLADES = [
  poly((-50, 46), (49, 41), (53, 41), (45, 51)),
  poly((-90, 61), (37, 54), (41, 54), (30, 66)),
  poly((-30, 75), (24, 71), (28, 71), (22, 78)),
]
MARK_BBOX = (-88, 0, 206, 100)
# Shorter blades for app icons, so the R can grow inside the adaptive safe zone.
ICON_BLADES = [
  poly((-26, 46), (49, 41), (53, 41), (45, 51)),
  poly((-52, 61), (37, 54), (41, 54), (30, 66)),
  poly((-10, 75), (24, 71), (28, 71), (22, 78)),
]
ICON_BBOX = (-52, 0, 206, 100)
ARC_C = (198, 6)
ARC_R = (16, 30, 44)
MARK_LINK_BBOX = (-88, ARC_C[1] - ARC_R[-1] - 4, ARC_C[0] + ARC_R[-1] + 4, 100)
ICON_LINK_BBOX = (-52,) + MARK_LINK_BBOX[1:]


def arcs_d():
  out = []
  for r in ARC_R:
    a0, a1 = math.radians(-78), math.radians(-12)
    x0, y0 = ARC_C[0] + r * math.cos(a0), ARC_C[1] + r * math.sin(a0)
    x1, y1 = ARC_C[0] + r * math.cos(a1), ARC_C[1] + r * math.sin(a1)
    out.append(f'M{x0:.2f},{y0:.2f} A{r},{r} 0 0,1 {x1:.2f},{y1:.2f}')
  return ' '.join(out)


# --- Wordmark glyphs: upright, cap 100, heavy and wide; italicised on output.
# Left stems start with a pointed spur at the top-left, echoing the mark.
V, H = 30, 22  # vertical / horizontal stroke weights


def glyph_R():
  return 142, [[
    ('M', (-16, 0)), ('L', (110, 0)),
    ('C', (129, 0), (142, 12), (142, 30)), ('C', (142, 46), (131, 57), (115, 60)),
    ('L', (146, 100)), ('L', (114, 100)), ('L', (86, 61)), ('L', (V, 61)), ('L', (V, 100)), ('L', (0, 100)),
    ('L', (0, 24)),
  ], [
    ('M', (V, H)), ('L', (106, H)),
    ('C', (112, H), (116, 25), (116, 30)), ('C', (116, 36), (112, 40), (106, 40)), ('L', (V, 40)),
  ]]


def glyph_D():
  return 142, [[
    ('M', (-16, 0)), ('L', (100, 0)),
    ('C', (125, 0), (142, 17), (142, 42)), ('L', (142, 58)), ('C', (142, 83), (125, 100), (100, 100)),
    ('L', (0, 100)), ('L', (0, 24)),
  ], [
    ('M', (V, H)), ('L', (96, H)), ('C', (108, H), (115, 28), (115, 40)), ('L', (115, 60)),
    ('C', (115, 72), (108, 79), (96, 79)), ('L', (V, 79)),
  ]]


GLYPHS = {
  'R': glyph_R,
  'D': glyph_D,
  'Y': lambda: (138, [poly((0, 0), (33, 0), (69, 37), (105, 0), (138, 0), (83, 57), (83, 100), (55, 100),
                           (55, 57))]),
  'N': lambda: (138, [poly((-16, 0), (29, 0), (111, 64), (111, 0), (138, 0), (138, 100), (109, 100), (V, 36),
                           (V, 100), (0, 100), (0, 24))]),
  'E': lambda: (124, [poly((-16, 0), (124, 0), (120, H), (V, H), (V, 40), (110, 40), (106, 60), (V, 60), (V, 79),
                           (124, 79), (124, 100), (0, 100), (0, 24))]),
  'X': lambda: (146, [poly((0, 0), (35, 0), (73, 35), (111, 0), (146, 0), (91, 50), (146, 100), (111, 100),
                           (73, 65), (35, 100), (0, 100), (55, 50))]),
  'L': lambda: (114, [poly((-16, 0), (V, 0), (V, 79), (114, 79), (114, 100), (0, 100), (0, 24))]),
  'I': lambda: (V, [poly((-16, 0), (V, 0), (V, 100), (0, 100), (0, 24))]),
  'K': lambda: (138, [poly((-16, 0), (V, 0), (V, 37), (93, 0), (135, 0), (61, 44), (140, 100), (100, 100),
                           (40, 56), (V, 64), (V, 100), (0, 100), (0, 24))]),
}
ITALIC = 0.36
GAP = 17


def word(text):
  """Returns [(index, d)], width for an italic wordmark at cap 100."""
  x = 0
  out = []
  for i, ch in enumerate(text):
    if ch == ' ':
      x += 46
      continue
    w, shape = GLYPHS[ch]()
    if i and ch in 'RDNELIK':
      x += 16  # the pointed spur overhangs into the gap
    sh = xform(shape, lambda px, py, ox=x: (px + ox + (100 - py) * ITALIC, py))
    out.append((i, d_of(sh)))
    x += w + GAP
  return out, x - GAP + 100 * ITALIC


# --- SVG helpers
def grads(dark=True):
  if dark:
    metal = ('<stop offset="0" stop-color="#FFFFFF"/><stop offset="0.45" stop-color="#F1F2F4"/>'
             '<stop offset="0.75" stop-color="#C9CDD3"/><stop offset="1" stop-color="#9DA3AB"/>')
  else:
    metal = ('<stop offset="0" stop-color="#4A5058"/><stop offset="0.5" stop-color="#22262C"/>'
             '<stop offset="1" stop-color="#0B0B0F"/>')
  word = ('<stop offset="0" stop-color="#FFFFFF"/><stop offset="0.55" stop-color="#EEF0F2"/>'
          '<stop offset="1" stop-color="#B4B9C0"/>') if dark else (
          '<stop offset="0" stop-color="#2A2E35"/><stop offset="1" stop-color="#0B0B0F"/>')
  return f'''<defs>
  <linearGradient id="gMetal" x1="0" y1="0" x2="0.55" y2="1">{metal}</linearGradient>
  <linearGradient id="gRed" x1="0.2" y1="0" x2="0.6" y2="1">
    <stop offset="0" stop-color="#FF3B3B"/><stop offset="0.5" stop-color="{RED}"/><stop offset="1" stop-color="#A30008"/>
  </linearGradient>
  <linearGradient id="gBlade" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="{RED}" stop-opacity="0.35"/><stop offset="0.35" stop-color="{RED}"/>
    <stop offset="1" stop-color="#FF2A2A"/>
  </linearGradient>
  <linearGradient id="gWord" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="0" y2="100">{word}</linearGradient>
  <filter id="soft" x="-20%" y="-50%" width="140%" height="200%"><feGaussianBlur stdDeviation="3"/></filter>
</defs>'''


def mark_group(link=False, mono=None, glow=True, blades=None):
  blades = blades or MARK_BLADES
  if mono:
    s = (f'<path fill="{mono}" d="{d_of(blades)}"/><path fill="{mono}" d="{d_of(MARK_SLASH)}"/>'
         f'<path fill="{mono}" d="{d_of(MARK_WHITE)}"/>')
  else:
    s = ''
    if glow:
      s += f'<path fill="{RED}" opacity="0.55" filter="url(#soft)" d="{d_of(MARK_SLASH)}"/>'
    s += (f'<path fill="url(#gBlade)" d="{d_of(blades)}"/>'
          f'<path fill="url(#gRed)" d="{d_of(MARK_SLASH)}"/>'
          f'<path fill="url(#gMetal)" d="{d_of(MARK_WHITE)}"/>')
  if link:
    s += f'<path fill="none" stroke="{mono or RED}" stroke-width="8" stroke-linecap="round" d="{arcs_d()}"/>'
  return s


def word_group(text, red_from, mono=None):
  parts, w = word(text)
  base = mono or 'url(#gWord)'
  red = mono or 'url(#gRed)'
  return ''.join(f'<path fill="{red if red_from is not None and i >= red_from else base}" fill-rule="evenodd" '
                 f'd="{d}"/>' for i, d in parts), w


def fit(bbox, bx, by, bw, bh):
  x0, y0, x1, y1 = bbox
  s = min(bw / (x1 - x0), bh / (y1 - y0))
  tx = bx + (bw - (x1 - x0) * s) / 2 - x0 * s
  ty = by + (bh - (y1 - y0) * s) / 2 - y0 * s
  return f'translate({tx:.2f},{ty:.2f}) scale({s:.4f})'


def write(name, body, w, h):
  with open(os.path.join(OUT, name), 'w') as f:
    f.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">\n{body}\n</svg>\n')


TAG_FONT = 'font-family="Avenir Next" font-weight="600"'


def tagline(text, x, y, size, spacing, fg):
  t = text.replace('•', f'<tspan fill="{RED}">•</tspan>')
  return (f'<text x="{x}" y="{y}" text-anchor="middle" {TAG_FONT} font-size="{size}" letter-spacing="{spacing}" '
          f'fill="{fg}">{t}</text>')


# --- App icon: the tile is the *visible* launcher area (72dp of the 108dp canvas).
def tile_bg(S, rx):
  return f'''<defs>
  <radialGradient id="gTileHi" cx="0.25" cy="0.1" r="0.9">
    <stop offset="0" stop-color="#2A2D33"/><stop offset="0.55" stop-color="{ONYX}"/><stop offset="1" stop-color="#040406"/>
  </radialGradient>
  <radialGradient id="gRim" cx="1" cy="1" r="0.55">
    <stop offset="0" stop-color="{RED}" stop-opacity="0.75"/><stop offset="0.6" stop-color="{RED}" stop-opacity="0.12"/>
    <stop offset="1" stop-color="{RED}" stop-opacity="0"/>
  </radialGradient>
  <linearGradient id="gStripe" x1="0" y1="1" x2="1" y2="0">
    <stop offset="0" stop-color="{RED}" stop-opacity="0"/><stop offset="1" stop-color="{RED}"/>
  </linearGradient>
  <clipPath id="tc"><rect width="{S}" height="{S}" rx="{rx}"/></clipPath>
</defs>
<g clip-path="url(#tc)">
  <rect width="{S}" height="{S}" fill="url(#gTileHi)"/>
  <path fill="#FFFFFF" fill-opacity="0.045" d="M0,{S*0.30} L{S*0.30},0 L{S*0.55},0 L0,{S*0.55} Z"/>
  <rect width="{S}" height="{S}" fill="url(#gRim)"/>
  <path fill="url(#gStripe)" d="M{S*0.62},{S} L{S},{S*0.62} L{S},{S*0.70} L{S*0.70},{S} Z"/>
</g>
<rect x="1.5" y="1.5" width="{S-3}" height="{S-3}" rx="{rx-1.5}" fill="none" stroke="#FFFFFF" stroke-opacity="0.08" stroke-width="3"/>'''


def app_icon(link, mono=False):
  S = 512
  body = f'<rect width="{S}" height="{S}" rx="112" fill="#FFFFFF"/>' if mono else tile_bg(S, 112) + grads(True)
  bbox = ICON_LINK_BBOX if link else ICON_BBOX
  g = mark_group(link, mono=ONYX if mono else None, blades=ICON_BLADES)
  body += f'<g transform="{fit(bbox, S * 0.07, S * 0.16, S * 0.86, S * 0.64)}">{g}</g>'
  write(f'icon_{"link" if link else "nav"}{"_mono" if mono else ""}.svg', body, S, S)


def lockup(link, dark=True):
  W, Hh = 1400, 780
  bgc = ONYX if dark else '#F5F5F7'
  fg = WHITE if dark else ONYX
  body = f'<rect width="{W}" height="{Hh}" fill="{bgc}"/>' + grads(dark)
  bbox = MARK_LINK_BBOX if link else MARK_BBOX
  body += f'<g transform="{fit(bbox, 300, 50, 800, 320)}">{mark_group(link)}</g>'
  text = 'RYDNEX LINK' if link else 'RYDNEX'
  s, w = word_group(text, 7 if link else 5)
  sc = (1180 if link else 900) / w
  body += f'<g transform="translate({(W - w * sc) / 2:.1f},430) scale({sc:.4f})">{s}</g>'
  tag = 'CONNECT  •  NOTIFY  •  STAY ON TRACK' if link else 'RIDE  •  CONNECT  •  EXPLORE'
  body += tagline(tag, W / 2, 430 + 100 * sc + 80, 38, 14, fg)
  write(f'lockup_{"link" if link else "nav"}_{"dark" if dark else "light"}.svg', body, W, Hh)


# Progress bar slot used by MotoSplashView (BAR_L/T/R/B on a 2160x1080 canvas).
BAR = (1267, 699, 1973, 725)


def splash(dark, backdrop_only=False, progress=None):
  W, Hh = 2160, 1080
  bgc = ONYX if dark else '#F5F5F7'
  fg = WHITE if dark else ONYX
  sub = '#8A9098' if dark else TITANIUM
  body = f'''<defs>
  <radialGradient id="gVig" cx="0.3" cy="0.45" r="0.8">
    <stop offset="0" stop-color="{'#1C1E23' if dark else '#FFFFFF'}"/><stop offset="1" stop-color="{bgc}"/>
  </radialGradient>
  <radialGradient id="gHalo" cx="0.5" cy="0.5" r="0.5">
    <stop offset="0" stop-color="{RED}" stop-opacity="{0.30 if dark else 0.12}"/>
    <stop offset="1" stop-color="{RED}" stop-opacity="0"/>
  </radialGradient>
  <linearGradient id="gSl" x1="0" y1="1" x2="1" y2="0">
    <stop offset="0" stop-color="{RED}" stop-opacity="0"/><stop offset="1" stop-color="{RED}"/>
  </linearGradient>
  <linearGradient id="gGr" x1="0" y1="1" x2="1" y2="0">
    <stop offset="0" stop-color="{TITANIUM}" stop-opacity="0"/><stop offset="1" stop-color="{TITANIUM}" stop-opacity="0.75"/>
  </linearGradient>
  <linearGradient id="gBar" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#C4050C"/><stop offset="1" stop-color="#FF2A36"/>
  </linearGradient>
  <filter id="bglow"><feGaussianBlur stdDeviation="9"/></filter>
</defs>
<rect width="{W}" height="{Hh}" fill="url(#gVig)"/>'''
  # Racing slashes, as in the reference banner. Content stays inside a 16:9 crop.
  for x, wd, f in [(1520, 110, 'gSl'), (1660, 46, 'gSl'), (1740, 90, 'gGr'), (1860, 34, 'gGr')]:
    body += f'<path fill="url(#{f})" d="M{x},{Hh} L{x + 260},{Hh - 260} L{x + 260 + wd},{Hh - 260} L{x + wd},{Hh} Z"/>'
  body += ('<path fill="url(#gSl)" d="M0,330 L330,0 L352,0 L0,352 Z" opacity="0.55"/>'
           '<path fill="url(#gGr)" d="M0,420 L420,0 L432,0 L0,432 Z" opacity="0.6"/>')
  if not backdrop_only:
    body += grads(dark)
    body += '<ellipse cx="640" cy="520" rx="560" ry="360" fill="url(#gHalo)"/>'
    body += f'<g transform="{fit(MARK_BBOX, 170, 330, 960, 380)}">{mark_group(False)}</g>'
    bl, bt, br, bb = BAR
    s, w = word_group('RYDNEX', 5)
    sc = (br - bl) / w
    body += f'<g transform="translate({bl},445) scale({sc:.4f})">{s}</g>'
    body += tagline('RIDE  •  CONNECT  •  EXPLORE', (bl + br) / 2, 445 + 100 * sc + 72, 33, 13, fg)
    r = (bb - bt) / 2
    body += (f'<rect x="{bl}" y="{bt}" width="{br - bl}" height="{bb - bt}" rx="{r}" fill="#000000" '
             f'fill-opacity="{0.5 if dark else 0.07}" stroke="{fg}" stroke-opacity="0.2" stroke-width="2"/>')
    body += (f'<text x="{(bl + br) / 2}" y="{bb + 62}" text-anchor="middle" {TAG_FONT} font-size="25" '
             f'letter-spacing="9" fill="{sub}">LOADING</text>')
    if progress:
      pw = (br - bl) * progress
      body += (f'<rect x="{bl}" y="{bt}" width="{pw}" height="{bb - bt}" rx="{r}" fill="#FF1F2D" opacity="0.8" '
               f'filter="url(#bglow)"/><rect x="{bl}" y="{bt}" width="{pw}" height="{bb - bt}" rx="{r}" '
               f'fill="url(#gBar)"/>')
  name = f'splash_{"dark" if dark else "light"}{"_bg" if backdrop_only else ""}.svg'
  write(('preview_' if progress else '') + name, body, W, Hh)


if __name__ == '__main__':
  for link in (False, True):
    app_icon(link)
    app_icon(link, mono=True)
    for dark in (True, False):
      lockup(link, dark)
  for dark in (True, False):
    splash(dark)
    splash(dark, backdrop_only=True)
    splash(dark, progress=0.62)
