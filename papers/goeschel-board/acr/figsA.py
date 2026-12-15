import json, math, numpy as np, matplotlib, ezdxf
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.patches import Polygon, Circle, Rectangle
plt.rcParams.update({'font.family': 'serif', 'font.serif': ['DejaVu Serif'], 'mathtext.fontset': 'dejavuserif', 'font.size': 7.5,
                     'axes.linewidth': 0.6, 'xtick.major.width': 0.5, 'ytick.major.width': 0.5, 'legend.frameon': False, 'pdf.fonttype': 42})
ACR, EDGE, KN, BALL, DIM = '#cfe3ea', '#4a6a75', '#c0392b', '#2f6fb3', '#0f6e56'
mid = ezdxf.readfile('acr/middle.dxf').modelspace()
polys = sorted([[tuple(p[:2]) for p in e.get_points()] for e in mid.query('LWPOLYLINE')], key=len)
outer, chan = polys[0], polys[-1]
holes = [(e.dxf.center.x, e.dxf.center.y, e.dxf.radius) for e in mid.query('CIRCLE')]
pegs = [(e.dxf.center.x, e.dxf.center.y, e.dxf.radius) for e in ezdxf.readfile('acr/pegs.dxf').modelspace().query('CIRCLE') if abs(e.dxf.radius - 1.475) < 1e-6]
M = json.load(open('acr/measured.json')); B = 2 ** (1 / 1.16)
knives = [(32.8 + 30 * k, 262.75 - 54.99 * k) for k in range(5)]

def board(ax):
    ax.add_patch(Polygon(outer, closed=True, fc=ACR, ec=EDGE, lw=0.5))
    ax.add_patch(Polygon(chan, closed=True, fc='white', ec=EDGE, lw=0.5))
    for x, y, r in holes: ax.add_patch(Circle((x, y), r, fc='white', ec=EDGE, lw=0.4))
    for x, y, r in pegs: ax.add_patch(Circle((x, y), r, fc='#333', ec='none'))

# Fig: full board
fig, ax = plt.subplots(figsize=(2.3, 3.9)); ax.set_aspect('equal'); ax.axis('off'); board(ax)
for k, (x, y) in enumerate(knives): ax.plot(x, y + 1.6, marker='v', ms=2.6, color=KN, mec='none')
for k in range(5): ax.text(29.5 + 30 * k - 12, 296 - 55 * k, f'S{k+1}', fontsize=6, ha='right')
vals = ['1', '1.82', '3.30', '6.01', '10.9', '19.8+']
for k, v in enumerate(vals): ax.text(29.5 + 30 * k, -7, v, ha='center', fontsize=5.0)
ax.text(-4, -7, '$x$:', ha='right', fontsize=5.6)
ax.text(100, 359, 'reservoir', ha='center', fontsize=6, color=EDGE)
ax.annotate('', (0, 383), (205, 383), arrowprops=dict(arrowstyle='<->', lw=0.5)); ax.text(102.5, 386, '205 mm', ha='center', fontsize=6)
ax.annotate('', (214, 0), (214, 375), arrowprops=dict(arrowstyle='<->', lw=0.5)); ax.text(218, 187, '375 mm', rotation=90, va='center', fontsize=6)
ax.set_xlim(-8, 225); ax.set_ylim(-12, 392)
fig.savefig('fig/acr_board.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)

# Fig: stage 1 detail
fig, ax = plt.subplots(figsize=(3.4, 3.0)); ax.set_aspect('equal'); ax.axis('off'); board(ax)
ax.set_xlim(4, 76); ax.set_ylim(236, 322)
def dim(p, q, t, off=(0, 0), **kw):
    ax.annotate('', p, q, arrowprops=dict(arrowstyle='<->', lw=0.45, color=DIM, shrinkA=0, shrinkB=0))
    ax.text((p[0] + q[0]) / 2 + off[0], (p[1] + q[1]) / 2 + off[1], t, fontsize=5.6, color=DIM, ha='center', va='center', **kw)
dim((27.58, 304), (31.42, 304), '3.84', off=(-5, 0))
dim((32.5, 274.0), (38.5, 274.0), '6.00', off=(0, -2.4))
dim((41.6, 277.69), (41.6, 282.89), '5.20', off=(3.2, 0))
ax.plot([29.5, 29.5], [262, 296], color='0.5', lw=0.4, ls=(0, (3, 2)))
dim((29.5, 266.5), (32.8, 266.5), '3.3', off=(-5.5, 0))
dim((20, 277.69), (20, 264.14), '13.6', off=(-4.2, 0))
ax.plot(*knives[0], marker='^', ms=3, color=KN, mec='none')
ax.annotate('knife', knives[0], (41, 262.5), fontsize=6, color=KN, arrowprops=dict(arrowstyle='->', lw=0.4, color=KN))
ax.annotate('ramp to S2', (48, 255), (52, 266), fontsize=6, arrowprops=dict(arrowstyle='->', lw=0.4))
ax.text(29, 248, 'bin 1', fontsize=6, ha='center'); ax.text(12, 318, 'from\nreservoir', fontsize=5.6, ha='left', va='top')
fig.savefig('fig/acr_stage.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)

# Fig: measured result
S = M['survival']; x = np.array([B ** k for k in range(6)])
fig, (a1, a2) = plt.subplots(1, 2, figsize=(3.5, 1.85), gridspec_kw=dict(width_ratios=[1.1, 1]))
xx = np.logspace(0, math.log10(25), 50)
a1.loglog(xx, xx ** -1.16, color='0.55', lw=0.8, label=r'design $x^{-1.16}$')
a1.loglog(xx, xx ** -M['alpha'], color=KN, lw=0.8, ls='--', label=rf'fit $\hat\alpha={M["alpha"]:.2f}$')
a1.loglog(x[:5], S[:5], 'o', ms=3.2, color=BALL, label='observed')
a1.set_xlabel('bin value $x$'); a1.set_ylabel(r'$P(X\geq x)$'); a1.set_xticks([1, 2, 5, 10, 20]); a1.set_xticklabels(['1', '2', '5', '10', '20'])
a1.set_ylim(6e-4, 1.4); a1.legend(fontsize=5.6, loc='lower left')
h = np.array(M['hazards']); lo = np.array([w[0] for w in M['wilson']]); hi = np.array([w[1] for w in M['wilson']])
a2.errorbar(range(1, 6), h, yerr=[h - lo, hi - h], fmt='o', ms=3, color=BALL, lw=0.6, capsize=1.5)
a2.axhline(M['p'], color=KN, lw=0.6, ls='--'); a2.axhline(0.5, color='0.6', lw=0.6)
for k, r in enumerate(M['reach']): a2.text(k + 1, 0.36, str(r), ha='center', fontsize=5)
a2.text(0.5, 0.40, 'particles reaching:', fontsize=5, ha='left')
a2.set_ylim(0.33, 1.04); a2.set_xlim(0.4, 5.6); a2.set_xticks(range(1, 6)); a2.set_xlabel('stage $k$'); a2.set_ylabel('retention fraction')
fig.tight_layout(w_pad=1.2)
fig.savefig('fig/acr_result.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)
print('ok')
