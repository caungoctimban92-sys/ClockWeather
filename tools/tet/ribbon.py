# Vẽ chữ "Chúc Mừng Năm Mới" uốn cong theo dải lụa (4x5, 4x6) thẳng vào ảnh nền.
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np, math, sys
FONT='/mnt/project-files/dong-ho-thoi-tiet/widget-tet-2027/nguon/Roboto-Bold.ttf'
TXT='Chúc Mừng Năm Mới'
CFG={'46':dict(xs=(0.26,0.74),fit=(0.26,0.74),thick=0.058,size=0.47,ys=(0.53,0.66)),
     '45':dict(xs=(0.09,0.39),fit=(0.105,0.40),thick=0.046,size=0.47,ys=(0.80,0.90))}
def run(n,path):
    c=CFG[n]; im=Image.open(path).convert('RGBA'); a=np.asarray(im.convert('RGB')).astype(int); h,w,_=a.shape
    r,g,b=a[...,0],a[...,1],a[...,2]; red=(r>140)&(r-g>90)&(r-b>80)
    y0,y1=int(h*c['ys'][0]),int(h*c['ys'][1]); X=[];Y=[]
    for x in range(int(w*c['fit'][0]),int(w*c['fit'][1]),4):
        ys=np.where(red[y0:y1,x])[0]
        if len(ys)>20: X.append(x); Y.append(ys.max()+y0)
    p=np.polyfit(X,Y,2); t=c['thick']*h
    cy=lambda x: np.polyval(p,x)-t/2
    dy=lambda x: np.polyval(np.polyder(p),x)
    S=3; fs=int(c['size']*t*S); font=ImageFont.truetype(FONT,fs)
    widths=[font.getlength(ch) for ch in TXT]; total=sum(widths)
    xc=w*(c['xs'][0]+c['xs'][1])/2
    # đặt theo độ dài cung: đi từ giữa ra hai phía
    def x_at(s):  # s: arc length (px, full-res) from xc, signed
        x=xc; step=1 if s>0 else -1; acc=0.0
        while abs(acc)<abs(s):
            d=math.hypot(1,dy(x)); acc+=step*d; x+=step
        return x
    layer=Image.new('RGBA',(w*S,h*S),(0,0,0,0))
    asc,desc=font.getmetrics()
    pos=-total/2
    for ch,cw in zip(TXT,widths):
        mid=(pos+cw/2)/S; pos+=cw
        if ch==' ': continue
        x=x_at(mid); y=cy(x); ang=math.degrees(math.atan(dy(x)))
        g=Image.new('RGBA',(int(cw)+fs,asc+desc+fs),(0,0,0,0)); gd=ImageDraw.Draw(g)
        ox,oy=fs//2,fs//2
        gd.text((ox,oy),ch,font=font,fill=(255,233,178,255),stroke_width=max(1,fs//28),stroke_fill=(120,30,10,255))
        g=g.rotate(-ang,resample=Image.BICUBIC,expand=False)
        # neo: giữa ký tự, giữa thân chữ (tâm khoảng giữa đường cơ sở và đỉnh chữ thường)
        cx_g=ox+cw/2; cy_g=oy+asc*0.62
        layer.alpha_composite(g,(int(x*S-cx_g),int(y*S-cy_g)))
    layer=layer.resize((w,h),Image.LANCZOS)
    sh=layer.split()[3].filter(ImageFilter.GaussianBlur(3)); shadow=Image.new('RGBA',(w,h),(60,8,4,0)); shadow.putalpha(sh.point(lambda v:int(v*0.55)))
    out=im.copy(); out.alpha_composite(shadow,(0,3)); out.alpha_composite(layer)
    out.save(path)
for n in sys.argv[1:]: run(n,f'/home/user/out/bg_{n}.png')
