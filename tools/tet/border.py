# Viền vàng mảnh ánh kim quanh thẻ (Thuong yêu cầu): ~1.3dp, chuyển sắc vàng nhạt -> vàng đậm theo đường chéo.
from PIL import Image, ImageDraw, ImageFilter
import numpy as np
R={'46':90,'45':95,'44':96,'43':130,'42':115}
def add(im,n):
    w,h=im.size; dp=w/330.0; sw=1.3*dp; S=3
    m=Image.new('L',(w*S,h*S),0); d=ImageDraw.Draw(m)
    inset=sw/2+0.4*dp
    d.rounded_rectangle((inset*S,inset*S,(w-inset)*S,(h-inset)*S),radius=(R[n]-inset)*S,outline=255,width=int(sw*S))
    m=m.resize((w,h),Image.LANCZOS)
    yy,xx=np.mgrid[0:h,0:w].astype(np.float32)
    t=(xx/w*0.55+yy/h*0.45)                      # 0 góc trên trái -> 1 góc dưới phải
    # ánh kim: sáng ở trên trái, dịu ở giữa, sáng lại nhẹ ở dưới phải
    hi=np.array([255,238,190],np.float32); mid=np.array([226,174,84],np.float32); lo=np.array([246,208,128],np.float32)
    k=np.clip(t*2,0,1)[...,None]; k2=np.clip(t*2-1,0,1)[...,None]
    col=np.where(t[...,None]<0.5, hi*(1-k)+mid*k, mid*(1-k2)+lo*k2)
    gold=Image.fromarray(col.astype('uint8')).convert('RGBA'); gold.putalpha(m)
    glow=Image.new('RGBA',(w,h),(255,215,140,0)); glow.putalpha(m.filter(ImageFilter.GaussianBlur(2.5*dp)).point(lambda v:int(v*0.35)))
    out=im.copy(); out.alpha_composite(glow); out.alpha_composite(gold)
    out.putalpha(im.split()[3])
    return out
