import ezdxf, json
U = 6.0  # 1 sim unit = 6 mm (peg pitch)
mid = ezdxf.readfile('acr/middle.dxf').modelspace()
polys = [ [tuple(p[:2]) for p in e.get_points()] for e in mid.query('LWPOLYLINE')]
chan = max(polys[1:], key=len) if len(polys) > 1 else None
pts = sorted(polys, key=len)[-1]   # channel cutout (most vertices)
pegs = [(e.dxf.center.x, e.dxf.center.y, e.dxf.radius) for e in ezdxf.readfile('acr/pegs.dxf').modelspace().query('CIRCLE') if abs(e.dxf.radius-1.475)<1e-6]
segs = [(pts[i][0]/U, pts[i][1]/U, pts[(i+1)%len(pts)][0]/U, pts[(i+1)%len(pts)][1]/U) for i in range(len(pts))]
xs=[p[0] for p in pts]; ys=[p[1] for p in pts]
G = dict(unit_mm=U, segs=segs, pegs=[(x/U,y/U,r/U) for x,y,r in pegs], poly=[(x/U,y/U) for x,y in pts],
         bounds=[min(xs)/U-1, min(ys)/U-1, max(xs)/U+1, max(ys)/U+1],
         bins=[[16/U,43/U],[46/U,73/U],[76/U,103/U],[106/U,133/U],[136/U,163/U],[166/U,193/U]], count_y=25/U)
json.dump(G, open('acr/board.json','w'))
print(len(pts), 'verts;', len(pegs), 'pegs;', [len(p) for p in polys])
