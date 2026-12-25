import json, os, random
from PIL import Image, ImageDraw, ImageFilter
c=lambda v:max(0,min(1,v))
def grade(r,g,b,con,sat,sh,hi,lift):
    y=.2126*r+.7152*g+.0722*b
    out=[]
    for i,v in enumerate((r,g,b)):
        v=y+(v-y)*sat
        v=(v-.5)*con+.5
        v+=sh[i]*(1-y)**2+hi[i]*y**2
        out.append(c(lift+v*(1-lift)))
    return out
LUTS=[ # id,name,desc,kontras,saturasi,shadow,highlight,lift,scene
("senja","Senja Hangat","Highlight keemasan, bayangan lembut. Untuk golden hour.",1.05,1.1,(.03,0,-.03),(.08,.02,-.08),.02,0),
("teal","Teal Jingga","Bayangan teal, warna kulit hangat. Gaya sinema.",1.15,1.05,(-.07,.02,.08),(.08,.01,-.08),0,1),
("pudar","Film Pudar","Hitam terangkat dan warna kalem seperti cetakan lama.",.9,.75,(0,.02,.01),(.03,.01,-.03),.09,2),
("hutan","Hijau Hutan","Hijau lebih dalam dan sejuk untuk alam.",1.1,.9,(-.03,.03,0),(-.02,.03,-.04),0,3),
("malam","Neon Malam","Biru dan magenta pekat untuk lampu kota.",1.2,1.25,(.01,-.03,.1),(.06,-.03,.05),0,4),
("hitam","Hitam Putih Pekat","Monokrom dengan kontras tegas.",1.3,0,(0,0,0),(0,0,0),0,1)]
SKY=[((70,110,170),(250,180,110)),((60,130,170),(230,170,130)),((140,170,190),(225,215,195)),((150,180,190),(215,225,200)),((10,12,40),(90,40,100))]
def scene(k):
    random.seed(k); W,H=960,640
    im=Image.new("RGB",(W,H)); d=ImageDraw.Draw(im); a,b=SKY[k]
    for y in range(H):
        t=y/H; d.line([(0,y),(W,y)],fill=tuple(int(a[i]*(1-t)+b[i]*t) for i in range(3)))
    if k!=4: d.ellipse([620,190,730,300],fill=(255,232,180))
    for n,col in enumerate([(100,115,135),(60,100,75),(35,65,45)]):
        base=340+n*80
        pts=[(x,base+random.randint(-60,50)) for x in range(0,W+1,80)]
        d.polygon(pts+[(W,H),(0,H)],fill=col)
    if k==4:
        for x in range(20,W,95):
            h=random.randint(180,420); d.rectangle([x,H-h,x+75,H],fill=(18,16,34))
            for y in range(H-h+15,H-10,32):
                d.rectangle([x+15,y,x+32,y+14],fill=random.choice([(255,190,90),(60,210,230),(230,70,180)]))
    # sosok berjaket merah: acuan warna
    d.ellipse([250,420,300,470],fill=(214,160,125)); d.rounded_rectangle([235,470,315,600],30,fill=(180,60,50))
    return im.filter(ImageFilter.GaussianBlur(1))
items=[]
for i,name,desc,con,sat,sh,hi,lift,k in LUTS:
    f=lambda r,g,b:grade(r,g,b,con,sat,sh,hi,lift)
    with open(f"catalog/{i}.cube","w") as o:
        o.write(f'TITLE "{name}"\nLUT_3D_SIZE 33\n')
        for b in range(33):
            for g in range(33):
                for r in range(33): o.write("%.6f %.6f %.6f\n"%tuple(f(r/32,g/32,b/32)))
    src=scene(k); src.save(f"catalog/{i}_asli.jpg",quality=85)
    out=Image.new("RGB",src.size)
    out.putdata([tuple(round(v*255) for v in f(*(x/255 for x in p))) for p in src.getdata()])
    out.save(f"catalog/{i}.jpg",quality=85)
    items.append(dict(id=i,name=name,desc=desc))
json.dump(items,open("catalog/catalog.json","w"),indent=1,ensure_ascii=False)
