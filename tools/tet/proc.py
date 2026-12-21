from PIL import Image, ImageDraw, ImageFilter
import numpy as np, json
B='/home/user/bgs/'
R={'46':90,'45':95,'44':96,'43':130,'42':115}
# week bar geometry in crop px: x0,x1,y0,y1, number of original cells
BAR={'46':(72,1522,611,841,7),'45':(82,1613,758,1046,7),'44':(78,1836,761,1056,9),'43':(101,2057,1032,1420,7)}
info={}
def rr_mask(w,h,r,ss=4):
    m=Image.new('L',(w*ss,h*ss),0); ImageDraw.Draw(m).rounded_rectangle((0,0,w*ss-1,h*ss-1),r*ss,fill=255)
    return m.resize((w,h),Image.LANCZOS)
for n in ['46','45','44','43','42']:
    im=Image.open(B+'c'+n+'.png').convert('RGB'); a=np.asarray(im).astype(float); h,w,_=a.shape
    d={'w':w,'h':h}
    if n in BAR:
        x0,x1,y0,y1,nc=BAR[n]
        # gold cell bbox
        r,g,b=a[...,0],a[...,1],a[...,2]
        gold=(r>200)&(g>140)&(b<150)&(g-b>60)
        gold[:y0-20]=False; gold[y1+20:]=False
        ys,xs=np.where(gold)
        gx0,gx1,gy0,gy1=xs.min(),xs.max()+1,ys.min(),ys.max()+1
        d['gold']=[int(gx0),int(gy0),int(gx1),int(gy1)]
        # extract gold cell with rounded alpha (radius ~ 18% of width)
        gw,gh=gx1-gx0,gy1-gy0; pad=2
        cell=im.crop((gx0-pad,gy0-pad,gx1+pad,gy1+pad)).convert('RGBA')
        m=rr_mask(gw+2*pad,gh+2*pad,int(gw*0.16)+pad)
        cell.putalpha(m); cell.save(f'/home/user/out/tetw_today_{n}.png')
        # star mask to preserve (whitish, low saturation)
        mx=a.max(2); mn=a.min(2); sat=(mx-mn)/(mx+1)
        star=(sat<0.28)&(mx>170)
        ex=10
        work=im.copy(); wa=np.asarray(work).astype(float)
        cw=(x1-x0)/7
        if nc==9:
            cw9=(x1-x0)/9; hw=5
            sx=int(round(x0+cw9)); prof=a[y0+20:y1-20,sx-10:sx+11].sum(2).mean(0); sx=sx-10+int(prof.argmax())
            base=(a[:,sx-hw-4:sx-hw].mean(1,keepdims=True)+a[:,sx+hw+1:sx+hw+5].mean(1,keepdims=True))/2
            delta=a[y0:y1,sx-hw:sx+hw+1]-base[y0:y1]
            for k in range(1,8):
                c=int(round(x0+cw9*k)); pr=a[y0+20:y1-20,c-12:c+13].sum(2).mean(0); c=c-12+int(pr.argmax())
                L=a[:,c-hw-4:c-hw].mean(1); Rr=a[:,c+hw+1:c+hw+5].mean(1)
                for j in range(-hw,hw+1):
                    t=(j+hw+0.5)/(2*hw+1); wa[y0+6:y1-6,c+j]=(L*(1-t)+Rr*t)[y0+6:y1-6]
            work=Image.fromarray(wa.clip(0,255).astype('uint8'))
            srcx1=int(x0+cw9-10)   # inside cell1 before its (now removed) separator
        else:
            srcx1=int(x0+cw+20)
        s6=int(round(x0+6*cw))
        src=np.asarray(work.crop((int(x0-ex),y0-ex,srcx1,y1+ex)).transpose(Image.FLIP_LEFT_RIGHT)).astype(float)
        dw=int(x1+ex)-(s6-20 if nc==7 else s6-20)
        dx0=int(x1+ex)-dw
        if src.shape[1]!=dw:
            src=np.asarray(Image.fromarray(src.clip(0,255).astype('uint8')).resize((dw,src.shape[0]),Image.LANCZOS)).astype(float)
        # per-row gain so cell 7 continues cell 6's tint
        tgt=wa[y0-ex:y1+ex, s6-60:s6-25].mean(1)          # cell6 strip left of separator
        srs=src[:, 20+25:20+60].mean(1) if nc==7 else src[:, 10:45].mean(1)  # just right of mirrored separator
        gain=(tgt+1)/(srs+1)
        gain=np.asarray(Image.fromarray(np.clip(gain*100,0,255).astype('uint8')[:,None,:].repeat(3,1)).filter(ImageFilter.GaussianBlur(3)))[:,1,:].astype(float)/100
        src=src*gain[:,None,:]
        fm=np.ones(src.shape[:2]); f=10
        for i in range(f):
            v=i/f; fm[:,i]=np.minimum(fm[:,i],v); fm[i,:]=np.minimum(fm[i,:],v); fm[-1-i,:]=np.minimum(fm[-1-i,:],v); fm[:,-1-i]=np.minimum(fm[:,-1-i],v)
        region=wa[y0-ex:y1+ex, dx0:dx0+dw]
        wa[y0-ex:y1+ex, dx0:dx0+dw]=region*(1-fm[...,None])+src*fm[...,None]
        if nc==9:
            for k in range(1,7):
                c=int(round(x0+cw*k)); wa[y0:y1,c-hw:c+hw+1]+=delta
        out=Image.fromarray(wa.clip(0,255).astype('uint8'))
        # restore star pixels from original
        oa=np.asarray(out).astype(float)
        keep=star.copy(); keep[:int(h*0.88)]=False; keep[:, :int(w*0.92)]=False
        km=Image.fromarray((keep*255).astype('uint8')).filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2))
        kmf=np.asarray(km).astype(float)[...,None]/255
        oa=oa*(1-kmf)+a*kmf
        out=Image.fromarray(oa.clip(0,255).astype('uint8'))
        d['bar']=[x0,y0,x1,y1]
    else:
        out=im
    o=out.convert('RGBA'); o.putalpha(rr_mask(w,h,R[n])); o.save(f'/home/user/out/bg_{n}.png')
    info[n]=d
json.dump(info,open('/home/user/out/info.json','w'),indent=1); print(json.dumps(info))
