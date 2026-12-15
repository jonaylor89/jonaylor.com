# Model-parameter sweep: predicted stop fraction for the acrylic board (and the wall board for comparison)
import json, os, subprocess
from concurrent.futures import ThreadPoolExecutor
V = [('as used', {}), ('bouncier pegs (e=0.5)', {'EPEG': '0.5'}), ('bouncier walls (e=0.4)', {'EWALL': '0.4'}),
     ('low friction (0.3)', {'FRIC': '0.3'}), ('high friction (0.9)', {'FRIC': '0.9'}), ('rougher contacts', {'ROUGH': '0.2'})]
def acr(env, n=1000):
    e = dict(os.environ, NOBB='1', FEED='20', **env)
    return json.loads(subprocess.run(['node', 'acr/simA.js', str(n), '7'], env=e, capture_output=True, text=True, check=True).stdout.splitlines()[0])
def wall(env, n=2000):
    e = dict(os.environ, GEOM='final.json', R='0.177', NOBB='1', FEED='20', **env)
    return json.loads(subprocess.run(['node', 'sim.js', str(n), '7'], env=e, capture_output=True, text=True, check=True).stdout.strip().splitlines()[-1])
with ThreadPoolExecutor(2) as ex:
    A = list(ex.map(lambda v: acr(v[1]), V)); W = list(ex.map(lambda v: wall(v[1]), V))
    extra = dict(ball25=acr({'R': str(1.25/6)}), atneck=acr({'ATNECK': '1'}))
out = [dict(label=l, acr_p=a['p'], acr_h=a['hazards'], wall_p=w['p'], wall_h=w['hazards']) for (l, _), a, w in zip(V, A, W)]
json.dump(dict(rows=out, ball25=extra['ball25'], atneck=extra['atneck']), open('acr/sweep.json', 'w'), indent=1)
for r in out: print(r)
print('2.5mm', extra['ball25']['p'], extra['ball25']['hazards']); print('atneck', extra['atneck']['hazards'])
