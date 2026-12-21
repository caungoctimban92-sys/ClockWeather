# xoá ngôi sao trang trí giữa ô dự báo thứ 4 (4x6) vì nằm đúng chỗ chữ; lấp bằng vùng tương ứng của ô thứ 3
from PIL import Image
import numpy as np
im=Image.open('/home/user/out/bg_46.png'); a=np.asarray(im).astype(float)
cx,cy,rx,ry=1355,2190,85,85; sh=370
src=a[cy-ry:cy+ry, cx-sh-rx:cx-sh+rx].copy(); dst=a[cy-ry:cy+ry, cx-rx:cx+rx]
ring=lambda z: np.concatenate([z[:8].reshape(-1,4),z[-8:].reshape(-1,4),z[:,:8].reshape(-1,4),z[:,-8:].reshape(-1,4)]).mean(0)
g=(ring(dst)+1)/(ring(src)+1); g[3]=1; src=src*g
yy,xx=np.mgrid[-ry:ry,-rx:rx]; d=np.sqrt((xx/rx)**2+(yy/ry)**2); m=np.clip((1-d)/0.25,0,1)[...,None]
a[cy-ry:cy+ry, cx-rx:cx+rx]=dst*(1-m)+src*m
Image.fromarray(a.clip(0,255).astype('uint8')).save('/home/user/out/bg_46.png')
