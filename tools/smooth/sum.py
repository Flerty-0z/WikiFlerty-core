import json,sys,glob,collections
tot=collections.Counter(); g=collections.OrderedDict()
for f in sorted(glob.glob(sys.argv[1]+'/*.jsonl')):
    for l in open(f):
        o=json.loads(l)
        if 'screen' in o: tot['screens']+=1; continue
        if 'crash' in o: tot['crash']+=1; print('CRASH',o); continue
        if 'lost' in o: tot['lost']+=1; continue
        tot[o['kind']]+=1; tot['frames']+=o['frames']; b=False
        for j in o['jolts']:
            if j['kind']=='size-h': continue
            b=True; k=(o['path'].split(' > ')[-1][:40],o['on'][:30],o['kind'],j['kind'],j['label'][:60])
            g.setdefault(k,[0,j['px'],j['n'],j['d'],j['frame'],f.split('/')[-1][:6]]); g[k][0]+=1
        tot['bad']+=b
print(dict(tot))
for k,v in sorted(g.items(),key=lambda x:-x[1][2])[:int(sys.argv[2])]: print(v,k)
