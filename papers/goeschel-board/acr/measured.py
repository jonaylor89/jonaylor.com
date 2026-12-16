import json, math, numpy as np
from scipy.stats import chi2 as C, binom
n = [550, 201, 81, 14, 7, 0]; N = sum(n); K = 5; b = 2**(1/1.16)
R = [sum(n[k:]) for k in range(K)]
h = [n[k]/R[k] for k in range(K)]
p = sum(n[:K])/sum(R)
def wilson(s, t, z=1.96):
    ph = s/t; d = 1+z*z/t; c = (ph+z*z/(2*t))/d; w = z*math.sqrt(ph*(1-ph)/t+z*z/(4*t*t))/d; return c-w, c+w
chi = sum((n[k]-R[k]*p)**2/(R[k]*p*(1-p)) for k in range(K))
alpha = math.log(1/(1-p))/math.log(b)
se_p = math.sqrt(p*(1-p)/sum(R)); se_a = se_p/((1-p)*math.log(b))
# parametric bootstrap for alpha CI and chi2 p-value (small counts in late stages)
rng = np.random.default_rng(1); A=[]; X=[]
for _ in range(20000):
    left = N; c=[]
    for k in range(K): s = rng.binomial(left, p); c.append(s); left -= s
    c.append(left); Rb=[sum(c[k:]) for k in range(K)]; pb=sum(c[:K])/sum(Rb)
    A.append(math.log(1/(1-pb))/math.log(b)) if pb<1 else None
    X.append(sum((c[k]-Rb[k]*pb)**2/(Rb[k]*pb*(1-pb)) for k in range(K) if Rb[k]>0))
A=np.array(A); X=np.array(X)
exp = [N*p*(1-p)**k for k in range(K)] + [N*(1-p)**K]
share = lambda a: 0.2**(1-1/a)
out = dict(N=N, counts=n, reach=R, hazards=[round(x,3) for x in h], wilson=[[round(v,3) for v in wilson(n[k],R[k])] for k in range(K)],
  p=round(p,4), alpha=round(alpha,3), se_alpha=round(se_a,3), alpha_ci_boot=[round(float(np.percentile(A,2.5)),3), round(float(np.percentile(A,97.5)),3)],
  chi2=round(chi,2), chi2_p_asym=round(float(C.sf(chi,K-1)),3), chi2_p_boot=round(float((X>=chi).mean()),3),
  expected=[round(e,1) for e in exp], P_tail0=round((1-(1-p)**K)**N,3),
  share_top20_continuous=round(share(alpha),3), survival=[round(sum(n[k:])/N,4) for k in range(6)],
  h_first4_chi=None)
# homogeneity of first four stages only (stage 5 has R=7)
R4=R[:4]; p4=sum(n[:4])/sum(R4); out['chi2_first4']=round(sum((n[k]-R4[k]*p4)**2/(R4[k]*p4*(1-p4)) for k in range(4)),2); out['chi2_first4_p']=round(float(C.sf(out['chi2_first4'],3)),3)
json.dump(out, open('acr/measured.json','w'), indent=1); print(json.dumps(out, indent=1))
