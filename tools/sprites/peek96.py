import sys, json
from PIL import Image
uid=sys.argv[1]; cells=sys.argv[2].split(','); z=int(sys.argv[4]) if len(sys.argv)>4 else 4
a=json.load(open(f'out96/{uid}.json')); im=Image.open(f'out96/{uid}.png')
s=a['frameWidth']
o=Image.new('RGBA',(s*len(cells),s),(70,78,70,255))
for i,c in enumerate(cells):
    n,f=c.rsplit('@',1); r=a['animations'][n]['row']; f=int(f)
    o.alpha_composite(im.crop((f*s,r*s,f*s+s,r*s+s)),(i*s,0))
o.resize((o.width*z,o.height*z),Image.NEAREST).save(sys.argv[3])
