"""Render a looping 20-tick asset preview (not an in-game recording)."""
from pathlib import Path
import math
import numpy as np
from PIL import Image, ImageDraw, ImageFont

BASE = Path(__file__).resolve().parents[1]
ASSETS = BASE / 'resources/assets/dwstancesample/models/held'
OUT = BASE.parents[1] / '.local/weaponeditor/weapon-v2/demo'
OUT.mkdir(parents=True, exist_ok=True)
W,H=360,360

def load(name):
    vertices=[]; uv=[]; faces=[]
    for line in (ASSETS/(name+'.obj')).read_text().splitlines():
        p=line.split()
        if not p: continue
        if p[0]=='v': vertices.append(tuple(map(float,p[1:4])))
        if p[0]=='vt': uv.append(tuple(map(float,p[1:3])))
        if p[0]=='f': faces.append([tuple(int(v)-1 for v in x.split('/')[:2]) for x in p[1:]])
    return np.array(vertices),np.array(uv),faces,np.asarray(Image.open(ASSETS/(name+'.png')).convert('RGBA'))

def project(v):
    x,y,z=v.T
    return np.column_stack((.8*x-.6*z, -.9*y+.27*x+.36*z, .45*x+.25*y+.6*z))

def raster(data, bounds):
    vertices, uv, faces, tex=data
    a=project(vertices); lo,hi=bounds
    scale=min((W-50)/(hi[0]-lo[0]),(H-54)/(hi[1]-lo[1]))
    a[:,:2]=(a[:,:2]-(lo+hi)/2)*scale+[W/2,H/2]
    pixels=np.zeros((H,W,4),dtype=np.uint8); depth=np.full((H,W),-np.inf)
    for f in faces:
        v=np.array([a[i] for i,j in f]); t=np.array([uv[j] for i,j in f])
        x0=max(0,int(np.floor(v[:,0].min()))); x1=min(W-1,int(np.ceil(v[:,0].max())))
        y0=max(0,int(np.floor(v[:,1].min()))); y1=min(H-1,int(np.ceil(v[:,1].max())))
        if x1<x0 or y1<y0: continue
        xx,yy=np.meshgrid(np.arange(x0,x1+1)+.5,np.arange(y0,y1+1)+.5)
        den=(v[1,1]-v[2,1])*(v[0,0]-v[2,0])+(v[2,0]-v[1,0])*(v[0,1]-v[2,1])
        if abs(den)<1e-8: continue
        b0=((v[1,1]-v[2,1])*(xx-v[2,0])+(v[2,0]-v[1,0])*(yy-v[2,1]))/den
        b1=((v[2,1]-v[0,1])*(xx-v[2,0])+(v[0,0]-v[2,0])*(yy-v[2,1]))/den
        b2=1-b0-b1; d=b0*v[0,2]+b1*v[1,2]+b2*v[2,2]
        u=b0*t[0,0]+b1*t[1,0]+b2*t[2,0]; vv=b0*t[0,1]+b1*t[1,1]+b2*t[2,1]
        tx=np.clip((u*(tex.shape[1]-1)).astype(int),0,tex.shape[1]-1)
        ty=np.clip(((1-vv)*(tex.shape[0]-1)).astype(int),0,tex.shape[0]-1)
        rgba=tex[ty,tx]; sub=depth[y0:y1+1,x0:x1+1]
        mask=(b0>=-1e-6)&(b1>=-1e-6)&(b2>=-1e-6)&(d>sub)&(rgba[:,:,3]>10)
        pixels[y0:y1+1,x0:x1+1][mask]=rgba[mask]; sub[mask]=d[mask]
    return Image.fromarray(pixels)

models={}
for label,names in [('Crossbow I',['crossbow_1_empty','crossbow_1_cocking','crossbow_1_loaded']),('Crossbow II',['crossbow_2_empty','crossbow_2_cocking','crossbow_2_loaded']),('Bow',['bow_1_idle','bow_1_draw'])]:
    inputs=[load(n) for n in names]; points=np.concatenate([project(d[0]) for d in inputs]); bounds=(points[:,:2].min(axis=0),points[:,:2].max(axis=0))
    models[label]=[raster(d,bounds) for d in inputs]

font_path=r'C:\Windows\Fonts\arial.ttf'
font=ImageFont.truetype(font_path,20); small=ImageFont.truetype(font_path,15)
frames=[]
for tick in range(20):
    frame=Image.new('RGB',(1140,465),(20,25,32)); draw=ImageDraw.Draw(frame)
    draw.text((25,15),'WESTERN WEAPONS  |  ASSET ANIMATION PREVIEW',font=font,fill=(234,222,193))
    draw.text((25,43),'20 ticks / second • exported models • schematic arrow',font=small,fill=(151,164,176))
    for i,(label,imgs) in enumerate(models.items()):
        x=15+i*375; draw.rounded_rectangle((x,72,x+360,441),radius=10,fill=(31,39,47),outline=(63,77,87))
        draw.text((x+14,81),label,font=font,fill=(240,232,210))
        if i<2:
            index=0 if tick<10 else 1 if tick<14 else 2
            state=['EMPTY','COCKING','LOADED'][index]
            lower=0 if tick<2 else min(1,(tick-2)/5) if tick<7 else 1 if tick<14 else max(0,1-(tick-14)/6)
            offset=int(35*lower)- (12 if tick==0 else 0)
        else:
            index=1 if 3<=tick<16 else 0
            state='DRAWN' if index else 'IDLE'; offset=0
        frame.paste(imgs[index],(x,92+offset),imgs[index])
        draw=ImageDraw.Draw(frame); draw.text((x+14,414),state,font=small,fill=(187,204,192))
        if (i<2 and tick<4) or (i==2 and 16<=tick<20):
            q=tick if i<2 else tick-16
            ax=x+192-q*26; ay=177-q*10
            draw.line((ax,ay,ax+51,ay+20),fill=(234,216,163),width=3)
            draw.polygon([(ax-7,ay-3),(ax+3,ay-4),(ax+1,ay+4)],fill=(220,221,214))
    draw.text((1032,43),f'{tick:02d} / 19',font=small,fill=(151,164,176))
    frames.append(frame)
frames[0].save(OUT/'western-weapons-preview.gif',save_all=True,append_images=frames[1:],duration=50,loop=0,disposal=2,optimize=False)
frames[10].save(OUT/'western-weapons-preview-frame.png')
print(OUT/'western-weapons-preview.gif')
