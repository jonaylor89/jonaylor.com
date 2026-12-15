import json, math, numpy as np, matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.patches import Polygon, Circle, Rectangle, FancyArrowPatch
import geom as G
plt.rcParams.update({'font.family': 'serif', 'font.serif': ['DejaVu Serif'], 'mathtext.fontset': 'dejavuserif', 'font.size': 7.5,
                     'axes.linewidth': 0.6, 'xtick.major.width': 0.5, 'ytick.major.width': 0.5, 'legend.frameon': False, 'pdf.fonttype': 42})
WOOD, WOODE, PLY, KN, BALL = '#d9bf8f', '#6b4f2a', '#c49a5c', '#c0392b', '#2f6fb3'
R = {r['tag']: r for r in json.load(open('results.json'))}
B = 2 ** (1 / 1.16)

def draw_board(ax, lw=0.4, pegs=True):
    for k in range(G.NS):
        s = G.stage(k)
        for n, p in s['strips']:
            ax.add_patch(Polygon(p, closed=True, fc=PLY if 'hourglass' in n else WOOD, ec=WOODE, lw=lw))
        for w in s['wedges']: ax.add_patch(Polygon(w, closed=True, fc=WOODE, ec=WOODE, lw=0.2))
        if pegs:
            for c in s['pegs']: ax.add_patch(Circle(c, G.PEG_D / 2, fc='#333', ec='none'))
        kx, ky = s['knife']; ax.plot(kx, ky + 0.05, marker='^', ms=2.2, color=KN, mec='none')
    for n, p in G.specials()['strips']:
        ax.add_patch(Polygon(p, closed=True, fc='#e08a4a' if 'rail' in n else WOOD, ec=WOODE, lw=lw))

# ---------------- Fig. 1: concept
fig, ax = plt.subplots(figsize=(3.5, 2.3)); ax.set_aspect('equal'); ax.axis('off')
for k in range(4):
    x0, y0 = k * 2.2, -k * 1.25
    ax.add_patch(Rectangle((x0, y0 - 1.0), 1.6, 1.0, fc='#f4efe6', ec=WOODE, lw=0.6))
    xs = np.linspace(-1, 1, 60); ax.plot(x0 + 0.8 + 0.7 * xs, y0 - 0.95 + 0.6 * np.exp(-4 * xs ** 2), color=BALL, lw=0.8)
    ax.plot([x0 + 0.8, x0 + 0.8], [y0 - 1.0, y0 - 0.25], color=KN, lw=0.8, ls=(0, (2, 1)))
    ax.text(x0 + 0.8, y0 + 0.12, f'stage {k+1}', ha='center', fontsize=6.5)
    ax.annotate('', (x0 + 0.4, -5.25 + 0.0), (x0 + 0.4, y0 - 1.05), arrowprops=dict(arrowstyle='->', lw=0.6, color=KN))
    ax.text(x0 + 0.42, -5.55, f'$N/2^{{{k + 1}}}$', ha='center', fontsize=6.5, color=KN)
    ax.text(x0 + 0.42, -6.05, f'$x={B ** k:.2f}$' if k else '$x=1$', ha='center', fontsize=6.5)
    if k < 3:
        ax.annotate('', (x0 + 2.2 + 0.2, y0 - 1.25 + 0.05), (x0 + 1.25, y0 - 1.05), arrowprops=dict(arrowstyle='->', lw=0.6, color=BALL, connectionstyle='arc3,rad=0.25'))
        ax.text(x0 + 1.64, y0 - 0.72, r'$\frac{1}{2}$ pass', fontsize=5.5, color=BALL)
ax.text(0.4, -4.4, r'$\frac{1}{2}$ retained', fontsize=6, color=KN, ha='center')
ax.annotate('', (8.6, -5.3), (7.85, -4.85), arrowprops=dict(arrowstyle='->', lw=0.6, color=BALL))
ax.text(8.75, -5.55, r'$\cdots$', fontsize=8)
ax.text(-0.2, 1.0, 'input $N$', fontsize=6.5)
ax.set_xlim(-0.4, 9.4); ax.set_ylim(-6.3, 1.3)
fig.savefig('fig/concept.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)

# ---------------- Fig. 2: board layout
fig, ax = plt.subplots(figsize=(3.5, 4.4)); ax.set_aspect('equal'); ax.axis('off')
OL, OT = 8.0, 7.75
ax.add_patch(Rectangle((-OL, OT - 48), 36, 48, fc='#f7f3ea', ec=WOODE, lw=0.6))
draw_board(ax, lw=0.3)
RT = G.RES_TOP
for p in ([(-3.5, RT), (27.0, RT), (27.0, RT + 0.5), (-3.5, RT + 0.5)], [(27.0, RT + 0.5), (27.5, RT + 0.5), (27.5, 4.0), (27.0, 4.0)]):
    ax.add_patch(Polygon(p, closed=True, fc=WOOD, ec=WOODE, lw=0.3))
ax.add_patch(Circle(G.specials()['inlet'][:2], 0.5, fc='none', ec=KN, lw=0.6))
ax.text(23.5, 5.0, 'inlet', ha='center', fontsize=6, color=KN)
ax.text(12, 5.6, 'feed shelf (6°)', fontsize=6, rotation=5.5)
ax.text(-3.2, 2.1, 'neck', fontsize=6)
for k in range(G.NS):
    ax.text(k * G.STEP_X + 3.35, -k * G.STEP_Y - 1.6, f'S{k}', fontsize=6)
labs = ['1', '1.82', '3.30', '6.01', '10.9', '19.8', r'$\geq$36']
for k, t in enumerate(labs):
    ax.text(k * G.STEP_X + 1.5, G.FLOOR_Y - 1.6, t, ha='center', fontsize=5.8)
ax.text(-OL + 0.5, G.FLOOR_Y - 1.6, 'bin value $x$:', fontsize=5.8)
ax.annotate('', (-OL, OT + 1.0), (28, OT + 1.0), arrowprops=dict(arrowstyle='<->', lw=0.5))
ax.text(10, OT + 1.4, '36 in', ha='center', fontsize=6)
ax.annotate('', (29.2, OT), (29.2, OT - 48), arrowprops=dict(arrowstyle='<->', lw=0.5))
ax.text(29.6, -16, '48 in', rotation=90, fontsize=6, va='center')
ax.set_xlim(-8.5, 31); ax.set_ylim(OT - 48.6, OT + 2.2)
fig.savefig('fig/board.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)

# ---------------- Fig. 3: one stage
fig, ax = plt.subplots(figsize=(3.5, 3.4)); ax.set_aspect('equal'); ax.axis('off')
s0 = G.stage(1); ox, oy = G.STEP_X, -G.STEP_Y
for n, p in s0['strips']:
    if 'lower' in n: p = [(x, max(y, oy - 7.0)) for x, y in p]
    ax.add_patch(Polygon([(x - ox, y - oy) for x, y in p], closed=True, fc=PLY if 'hourglass' in n else WOOD, ec=WOODE, lw=0.5))
for w in s0['wedges']: ax.add_patch(Polygon([(x - ox, y - oy) for x, y in w], closed=True, fc=WOODE, ec=WOODE))
for c in s0['pegs']: ax.add_patch(Circle((c[0] - ox, c[1] - oy), G.PEG_D / 2, fc='#333'))
ax.add_patch(Rectangle((-G.T, -7.0), G.T, 8.3, fc=WOOD, ec=WOODE, lw=0.5))
kx, ky = G.KNIFE_X, G.KNIFE_Y
ax.plot(kx, ky + 0.06, marker='^', ms=4, color=KN, mec='none')
def dim(p, q, t, off=(0, 0), **kw):
    ax.annotate('', p, q, arrowprops=dict(arrowstyle='<->', lw=0.45, color='#0f6e56'))
    ax.text((p[0] + q[0]) / 2 + off[0], (p[1] + q[1]) / 2 + off[1], t, color='#0f6e56', fontsize=6, ha='center', va='center', **kw)
dim((0, 0.55), (G.W, 0.55), '3.000 in', (0, 0.17))
dim((0, ky - 0.35), (kx, ky - 0.35), f'{G.KNIFE_X:.3f} in (S0: {G.K0_X:.3f})', (0.25, -0.2))
dim((-0.55, 0), (-0.55, ky), f'{-ky:.1f} in', (-0.35, 0), rotation=90)
dim((G.W + 0.45, G.ROW0 - 2 * G.ROWH), (G.W + 0.45, G.ROW0 - 3 * G.ROWH), '0.435', (0.33, 0), rotation=90)
ax.text(2.35, 0.18, 'throat 0.320', ha='left', fontsize=5.5, color='#0f6e56')
ax.annotate('', (1.55, -0.55), (2.3, 0.15), arrowprops=dict(arrowstyle='->', lw=0.4, color='#0f6e56'))
ax.text(-1.25, -1.2, 'plywood\nhourglass\npiece', fontsize=5.8, ha='center', color=WOODE)
ax.annotate('', (0.35, -0.9), (-0.7, -1.05), arrowprops=dict(arrowstyle='->', lw=0.4, color=WOODE))
ax.text(2.1, -4.0, 'knife edge', fontsize=5.8, color=KN)
ax.text(3.3, -5.3, 'ramp to\nnext stage', fontsize=5.8)
ax.text(0.6, -6.6, 'bin (stop)', fontsize=5.8)
ax.text(-1.4, -3.1, 'wedge', fontsize=5.8, color=WOODE)
ax.annotate('', (0.05, -2.35), (-0.75, -3.0), arrowprops=dict(arrowstyle='->', lw=0.4, color=WOODE))
ax.set_xlim(-1.9, 4.8); ax.set_ylim(-7.0, 1.0)
fig.savefig('fig/stage.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)

# ---------------- Fig. 4: simulation result
f = R['final']; C = np.array(f['counts']); N = C.sum()
fig, (a1, a2) = plt.subplots(1, 2, figsize=(3.5, 1.75), gridspec_kw=dict(width_ratios=[1.15, 1], wspace=0.42))
x = B ** np.arange(7); S = np.array([C[k:].sum() / N for k in range(7)])
xx = np.logspace(0, math.log10(45), 50)
a1.loglog(xx, xx ** -1.16, color='0.6', lw=0.8, label=r'target $x^{-1.16}$')
a1.loglog(xx, xx ** -f['alpha'], color=KN, lw=0.6, ls='--', label=rf'fit $\hat\alpha={f["alpha"]:.3f}$')
a1.loglog(x, S, 'o', ms=3, color=BALL, label='simulation')
a1.set_xlabel('bin value $x$'); a1.set_ylabel(r'$P(X\geq x)$'); a1.legend(fontsize=5.8, loc='lower left')
a1.set_xticks([1, 2, 5, 10, 20, 40]); a1.set_xticklabels(['1', '2', '5', '10', '20', '40'])
hz = [(C[k], C[k:].sum()) for k in range(6)]
ph = np.array([s / t for s, t in hz]); n = np.array([t for _, t in hz]); z = 1.96
lo = (ph + z * z / (2 * n) - z * np.sqrt(ph * (1 - ph) / n + z * z / (4 * n * n))) / (1 + z * z / n)
hi = (ph + z * z / (2 * n) + z * np.sqrt(ph * (1 - ph) / n + z * z / (4 * n * n))) / (1 + z * z / n)
a2.errorbar(range(6), ph, yerr=[ph - lo, hi - ph], fmt='o', ms=3, color=BALL, lw=0.6, capsize=1.5)
a2.axhline(f['p'], color=KN, lw=0.6, ls='--'); a2.axhline(0.5, color='0.6', lw=0.6)
a2.set_ylim(0.38, 0.62); a2.set_xticks(range(6)); a2.set_xlabel('stage $k$'); a2.set_ylabel('stop fraction')
fig.subplots_adjust(wspace=0.55)
fig.savefig('fig/result.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)

# ---------------- Fig. 5: sensitivity
fig, (a1, a2) = plt.subplots(1, 2, figsize=(3.5, 1.7), gridspec_kw=dict(wspace=0.45))
kps = [3.45, 3.55, 3.65, 3.75, 3.85]
xs = [k * G.P for k in kps]
a1.plot(xs, [R[f'knife{k}']['p_s15'] for k in kps], 'o-', ms=2.6, lw=0.7, color=BALL, label='stages 1–5')
a1.plot([x + 0.025 for x in xs], [R[f'knife{k}']['splits'][0] for k in kps], 's--', ms=2.4, lw=0.7, color=KN, label='stage 0')
a1.axhline(0.5, color='0.6', lw=0.5); a1.set_xlabel('knife position (in)'); a1.set_ylabel('stop fraction'); a1.legend(fontsize=5.6, loc='upper left')
offs = [-0.031, -0.016, 0, 0.016, 0.031]
ply = [R['plyTDX-0.031']['p'], R['plyTDX-0.016']['p'], R['final']['p'], R['plyTDX0.016']['p'], R['plyTDX0.031']['p']]
box = [R['boxTDX-0.016']['p'], R['boxTDX0.0']['p'], R['boxTDX0.016']['p']]
a2.plot([o * 64 for o in offs], ply, 'o-', ms=2.6, lw=0.7, color=PLY, label='plywood hourglass')
a2.plot([-1, 0, 1], box, 's-', ms=2.6, lw=0.7, color='0.35', label='stick funnel (box)')
a2.axhline(0.5, color='0.6', lw=0.5); a2.set_xlabel('funnel offset (1/64 in)'); a2.set_ylabel('pooled stop fraction'); a2.legend(fontsize=5.6, loc='upper right')
a2.set_xticks([-2, -1, 0, 1, 2])
fig.savefig('fig/sensitivity.pdf', bbox_inches='tight', pad_inches=0.01); plt.close(fig)
print('ok')
