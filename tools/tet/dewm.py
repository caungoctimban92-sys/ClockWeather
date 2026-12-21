# Bỏ các dấu sao chìm trắng mờ (Thuong yêu cầu xoá). Mô hình: lớp trắng phủ đều độ đục a trong hình sao 4 cánh
# |x|^p+|y|^p<=R^p (mép mềm). Tìm tâm/cỡ bằng tương quan rồi tách lớp trắng ra, giữ hình bên dưới.
import cv2, numpy as np, sys
B='/home/user/bgs/'
def star(R,p,size,soft=1.2):
    c=(size-1)/2; yy,xx=np.mgrid[0:size,0:size].astype(np.float32)
    x=np.abs(xx-c)/R; y=np.abs(yy-c)/R
    f=(x**p+y**p)**(1/p)            # 1 ở mép
    d=(1-f)*R                        # khoảng cách xấp xỉ vào trong (px)
    return np.clip(d/soft+0.5,0,1)
def fit(col,cx,cy,search=14):
    S=int(2*70)
    best=None
    gr=cv2.cvtColor(np.clip(col,0,255).astype(np.uint8),cv2.COLOR_BGR2GRAY).astype(np.float32)
    G=gr-cv2.GaussianBlur(gr,(0,0),20)
    for R in (44,46,48,50,52):
        for p in (0.55,0.62,0.7):
            m=star(R,p,S); mm=m-m.mean(); nm=np.sqrt((mm*mm).sum())
            for dx in range(-search,search+1,2):
                for dy in range(-search,search+1,2):
                    x0=cx+dx-S//2; y0=cy+dy-S//2
                    g=G[y0:y0+S,x0:x0+S]
                    if g.shape!=m.shape: continue
                    sc=float((mm*g).sum()/(nm*np.sqrt((g*g).sum())+1e-6))
                    if best is None or sc>best[0]: best=(sc,R,p,cx+dx,cy+dy)
    # tinh chỉnh 1px
    sc,R,p,bx,by=best
    for dx in (-1,0,1):
        for dy in (-1,0,1):
            m=star(R,p,S); mm=m-m.mean(); nm=np.sqrt((mm*mm).sum())
            x0=bx+dx-S//2; y0=by+dy-S//2; g=G[y0:y0+S,x0:x0+S]
            s2=float((mm*g).sum()/(nm*np.sqrt((g*g).sum())+1e-6))
            if s2>sc: sc,best=s2,(s2,R,p,bx+dx,by+dy)
    return best
def apply(path,centers):
    a=cv2.imread(path,cv2.IMREAD_UNCHANGED); P=150
    col=cv2.copyMakeBorder(a[...,:3],P,P,P,P,cv2.BORDER_REFLECT).astype(np.float32)
    for cx,cy in centers:
        sc,R,p,bx,by=fit(col,cx+P,cy+P)
        S=140; x0=bx-S//2; y0=by-S//2
        m=star(R+1.5,p,S,soft=1.6)
        reg=col[y0:y0+S,x0:x0+S]
        # nền dự đoán: vá vùng sao rồi làm mờ nhẹ; ước lượng độ đục a từ chỗ nền phẳng
        hard=(m>0.05).astype(np.uint8)
        bg=cv2.inpaint(np.clip(reg,0,255).astype(np.uint8),cv2.dilate(hard,np.ones((5,5),np.uint8)),9,cv2.INPAINT_TELEA).astype(np.float32)
        inner=m>0.95
        av=((reg-bg)/np.maximum(255-bg,1))[inner]
        aa=float(np.clip(np.median(av),0.05,0.8))
        A=(m*aa)[...,None]
        o=(reg-255*A)/np.maximum(1-A,0.05)
        o=np.clip(o,0,255).astype(np.uint8)
        # viền sao còn vệt mảnh: vá riêng dải viền
        ring=((m>0.02)&(m<0.98)).astype(np.uint8); ring=cv2.dilate(ring,np.ones((7,7),np.uint8))
        o=cv2.inpaint(o,ring,4,cv2.INPAINT_TELEA)
        col[y0:y0+S,x0:x0+S]=o.astype(np.float32)
        print(path.split('/')[-1],'sao tâm',bx-P,by-P,'R',R,'p',p,'a %.2f'%aa,'khớp %.2f'%sc)
    a[...,:3]=np.clip(col[P:-P,P:-P],0,255).astype(np.uint8); cv2.imwrite(path,a)
STARS={'42':[(1975,795)],'43':[(2045,1408)],'44':[(1866,1866),(1724,1742)],'45':[(1630,2110),(1503,1980)],'46':[(1484,2316),(1356,2188)]}

def fix46_card4():
    """Ô dự báo thứ 4 (4x6): sao nằm đè góc dưới phải ô kính; lấy lại góc và giữa ô từ ô thứ 3 (cách 370 px), khớp tông, mép mềm."""
    p=B+'c46_clean.png'; a=cv2.imread(p,cv2.IMREAD_UNCHANGED); col=a[...,:3].astype(np.float32)
    for (x0,y0,x1,y1) in [(1215,2060,1548,2420)]:
        src=col[y0:y1,x0-370:x1-370].copy(); dst=col[y0:y1,x0:x1]
        # khớp tông theo hàng/cột viền ngoài (nền quanh ô hơi khác tông)
        bd=8
        ring=lambda z: np.concatenate([z[:bd].reshape(-1,3),z[-bd:].reshape(-1,3),z[:,:bd].reshape(-1,3),z[:,-bd:].reshape(-1,3)]).mean(0)
        # khớp tông từng vùng: tỉ lệ nền mờ của đích/nguồn (đích bỏ qua chỗ sao cũ nhờ làm mờ rất rộng)
        g=(cv2.GaussianBlur(dst,(0,0),40)+1)/(cv2.GaussianBlur(src,(0,0),40)+1)
        src=src*g
        hh,ww=src.shape[:2]; fm=np.ones((hh,ww),np.float32); f=30
        for i in range(f):
            v=i/f; fm[i,:]=np.minimum(fm[i,:],v); fm[-1-i,:]=np.minimum(fm[-1-i,:],v); fm[:,i]=np.minimum(fm[:,i],v); fm[:,-1-i]=np.minimum(fm[:,-1-i],v)
        col[y0:y1,x0:x1]=dst*(1-fm[...,None])+src*fm[...,None]
    a[...,:3]=np.clip(col,0,255).astype(np.uint8); cv2.imwrite(p,a)

if __name__=='__main__':
    for n in sys.argv[1:]: apply(B+'c'+n+'_clean.png',STARS[n])
    if '46' in sys.argv[1:]: fix46_card4()
