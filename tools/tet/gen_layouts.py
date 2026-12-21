# Sinh 5 layout RemoteViews: ảnh nền của Thuong (fitXY) + chữ thật đặt theo toạ độ tỉ lệ đo trên ảnh.
OUT='/home/claude/clockweather/app/src/main/res/layout/'
A='xmlns:android="http://schemas.android.com/apk/res/android"'
def W(v): return f'{v*1000:.1f}'
def hsp(w): return '' if w<=0.0005 else f'<FrameLayout android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="{W(w)}"/>'
def vsp(h): return '' if h<=0.0005 else f'<FrameLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="{W(h)}"/>'
def place(box,inner,cid=None):
    x0,y0,x1,y1=[v/100 for v in box]
    idattr=f' android:id="@+id/{cid}"' if cid else ''
    return f'''<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical">{vsp(y0)}
<LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="{W(y1-y0)}" android:orientation="horizontal">{hsp(x0)}
<FrameLayout{idattr} android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="{W(x1-x0)}">
{inner}
</FrameLayout>{hsp(1-x1)}</LinearLayout>{vsp(1-y1)}</LinearLayout>'''
SH='android:shadowColor="#F0200402" android:shadowRadius="4" android:shadowDx="0" android:shadowDy="1.5"'
def tv(id,size,color,bold=False,lines=1,extra='',grav=None,w='wrap_content'):
    st='android:textStyle="bold"' if bold else ('' if 'fontFamily' in extra else 'android:fontFamily="sans-serif-medium"')
    g=f'android:gravity="{grav}"' if grav else ''
    return (f'<TextView android:id="@+id/{id}" android:layout_width="{w}" android:layout_height="wrap_content" '
            f'android:textSize="{size}dp" android:textColor="{color}" {st} android:maxLines="{lines}" android:ellipsize="end" '
            f'android:includeFontPadding="false" {g} {SH} {extra}/>')
GOLD='#FFFFD68F'; CREAM='#FFFFF4E8'; WHITE='#FFFFFFFF'; SOFT='#FFF8E8DC'; DIM='#FFF2DFD0'; LUN='#FFFFF4DC'; DGOLD='#FFFFDB9E'; RAIN='#FFE6F3FF'

def left_col(lunar_pill=True, gravity='center_vertical', clock=48, date=12):
    lun=(f'<TextView android:id="@+id/tLunar" android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginTop="4dp" '
         f'android:background="@drawable/tetw_g_lunar" android:paddingStart="11dp" android:paddingEnd="11dp" android:paddingTop="2dp" android:paddingBottom="2dp" '
         f'android:textSize="11dp" android:textColor="{LUN}" android:textStyle="bold" android:maxLines="1" android:includeFontPadding="false"/>') if lunar_pill else ''
    return f'''<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:layout_gravity="start|{gravity}" android:orientation="vertical">
<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical">
<ImageView android:layout_width="10dp" android:layout_height="11dp" android:src="@drawable/ic_pin" android:scaleType="fitCenter" android:contentDescription="Vị trí" android:tint="{DGOLD}"/>
{tv('tPlace',10.5,CREAM,extra='android:layout_marginStart="3dp" android:fontFamily="sans-serif-medium"',w='0dp" android:layout_weight="1')}
</LinearLayout>
<TextClock android:id="@+id/tClock" android:layout_width="wrap_content" android:layout_height="wrap_content" android:format12Hour="HH:mm" android:format24Hour="HH:mm"
 android:textSize="{clock}dp" android:textColor="{GOLD}" android:fontFamily="sans-serif-medium" android:includeFontPadding="false" android:maxLines="1" android:layout_marginTop="1dp"
 android:shadowColor="#AA3A0A00" android:shadowRadius="6" android:shadowDy="2"/>
{tv('tDate',date,CREAM,extra='android:layout_marginTop="2dp" android:fontFamily="sans-serif-medium"')}
{lun}
</LinearLayout>'''

def right_col(compact=False, pills=True, hilo=True, icon=(50,42)):
    iw,ih=icon; ts,ds=(22,12) if compact else (24,12.5)
    p=''
    if pills:
        p=f'''<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:orientation="horizontal" android:layout_marginTop="3dp">
<LinearLayout android:id="@+id/tRainBox" android:layout_width="wrap_content" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical"
 android:background="@drawable/tetw_g_pill" android:paddingStart="6dp" android:paddingEnd="7dp" android:paddingTop="2dp" android:paddingBottom="2dp">
<ImageView android:layout_width="10dp" android:layout_height="10dp" android:src="@drawable/ic_tet_umbrella" android:contentDescription="Khả năng mưa"/>
<TextView android:id="@+id/tRain" android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginStart="3dp" android:textSize="10dp" android:textColor="{WHITE}" android:maxLines="1" android:includeFontPadding="false"/>
</LinearLayout>
<TextView android:id="@+id/tAqi" android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginStart="5dp" android:background="@drawable/tetw_g_pill"
 android:paddingStart="7dp" android:paddingEnd="7dp" android:paddingTop="2dp" android:paddingBottom="2dp" android:textSize="10dp" android:textColor="{WHITE}" android:maxLines="1" android:includeFontPadding="false"/>
</LinearLayout>'''
    hl=tv('tHiLo',10.5,SOFT,extra='android:layout_marginTop="2dp"') if hilo else ''
    return f'''<LinearLayout android:id="@+id/tWeather" android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_gravity="end|center_vertical" android:orientation="vertical" android:gravity="end">
<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical">
<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:orientation="vertical" android:gravity="end">
{tv('tTemp',ts,WHITE,True)}
{tv('tDesc',ds,WHITE,True,extra='android:layout_marginTop="1dp"')}
</LinearLayout>
<ImageView android:id="@+id/tIcon" android:layout_width="{iw}dp" android:layout_height="{ih}dp" android:layout_marginStart="4dp" android:scaleType="fitCenter"/>
</LinearLayout>
{hl}
{p}
</LinearLayout>'''

def week(level, split, gold, sizes):
    dow,day,lun=sizes
    cells=[]
    for i in range(7):
        g=f'<ImageView android:id="@+id/wg{i}" android:layout_width="match_parent" android:layout_height="match_parent" android:layout_marginStart="1.5dp" android:layout_marginEnd="1.5dp" android:layout_marginTop="1dp" android:layout_marginBottom="1dp" android:scaleType="fitXY" android:src="@drawable/{gold}" android:visibility="gone"/>'
        # chữ ô thường (bóng tối) + bản cho ô hôm nay trên nền vàng (đỏ nâu, viền sáng nhẹ, không bóng đen); chỉ một bản hiện
        TS='android:shadowColor="#A6FFF4D2" android:shadowRadius="1.5" android:shadowDx="0" android:shadowDy="0.5" android:visibility="gone"'
        def tt(id,size,color,bold=False,extra=''):
            st='android:textStyle="bold"' if bold else 'android:fontFamily="sans-serif-medium"'
            return (f'<TextView android:id="@+id/{id}" android:layout_width="wrap_content" android:layout_height="wrap_content" '
                    f'android:textSize="{size}dp" android:textColor="{color}" {st} android:maxLines="1" android:includeFontPadding="false" {TS} {extra}/>')
        D=tv(f'wd{i}',dow,SOFT,extra='android:fontFamily="sans-serif-medium"')+tt(f'wdt{i}',dow,'#FF7E220A')
        N=tv(f'wn{i}',day,WHITE,True)+tt(f'wnt{i}',day,'#FF6A1404',True)
        lm='0dp' if level=='46' else '1dp'
        L=tv(f'wl{i}',lun,DIM,extra=f'android:layout_marginTop="{lm}"')+tt(f'wlt{i}',lun,'#FF7E220A',extra=f'android:layout_marginTop="{lm}"')
        if split:
            body=f'''<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical">
<FrameLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="{W(split)}">
<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_gravity="center">{D}</LinearLayout></FrameLayout>
<FrameLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="{W(1-split)}">
<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_gravity="center" android:orientation="vertical" android:gravity="center_horizontal">{N}{L}</LinearLayout></FrameLayout>
</LinearLayout>'''
        else:
            body=f'<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_gravity="center" android:orientation="vertical" android:gravity="center_horizontal">{D}<FrameLayout android:layout_width="1dp" android:layout_height="2dp"/>{N}{L}</LinearLayout>'
        cells.append(f'<FrameLayout android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1">{g}{body}</FrameLayout>')
    return '<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="horizontal">'+''.join(cells)+'</LinearLayout>'

def ev2(i,nsize=11.5,dsize=10,nlines=1):
    return f'''<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:layout_gravity="center_vertical" android:orientation="vertical">
{tv(f'e{i}n',nsize,WHITE,True,lines=nlines)}
{tv(f'e{i}d',dsize,DGOLD,extra='android:layout_marginTop="2dp"')}
</LinearLayout>'''

def ribbon(size):
    return tv('tRibbon',size,'#FFFFE6B0',True,grav='center',w='match_parent',extra='android:layout_gravity="center" android:text="Chúc Mừng Năm Mới" android:letterSpacing="0.02"')

def fc(i):
    return f'''<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_gravity="center" android:orientation="vertical" android:gravity="center_horizontal">
{tv(f'f{i}l',10.5,WHITE,True)}
<ImageView android:id="@+id/f{i}i" android:layout_width="28dp" android:layout_height="22dp" android:layout_marginTop="2dp" android:scaleType="fitCenter"/>
{tv(f'f{i}r',10.5,WHITE,True,extra='android:layout_marginTop="2dp"')}
<LinearLayout android:layout_width="wrap_content" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical" android:layout_marginTop="1dp">
<ImageView android:layout_width="8dp" android:layout_height="8dp" android:src="@drawable/ic_tet_umbrella" android:contentDescription="Khả năng mưa"/>
{tv(f'f{i}p',9.5,RAIN,extra='android:layout_marginStart="2dp"')}
</LinearLayout></LinearLayout>'''

def doc(n,layers):
    body='\n'.join(layers)
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Sinh tự động bởi tools/gen_layouts.py: ảnh nền {n} của Thuong (giãn đủ ô) + chữ thật đặt theo toạ độ tỉ lệ (%) đo trên ảnh. -->
<FrameLayout {A} android:id="@+id/tRoot" android:layout_width="match_parent" android:layout_height="match_parent">
<ImageView android:layout_width="match_parent" android:layout_height="match_parent" android:scaleType="fitXY" android:src="@drawable/tetw_bg_{n}" android:contentDescription="@null"/>
{body}
</FrameLayout>'''

def bar(px):  # px: x0,y0,x1,y1,w,h
    x0,y0,x1,y1,w,h=px; return (100*x0/w,100*y0/h,100*x1/w,100*y1/h)

L={}
L['42']=[place((4,4,62,96),left_col(clock=46)), place((48.5,22,90,95),right_col())]
L['43']=[place((4,2,62,60),left_col(clock=46)), place((48.5,14,90,60),right_col()),
         place(bar((101,1032,2057,1420,2160,1522)), week('43',None,'tetw_today_43',(10.5,16,9.5)))]
L['44']=[place((5,1,62,26.2),left_col(False,'bottom',clock=44,date=11.5)),
         place((4.9,26.4,23.3,32.4),tv('tLunar',11,LUN,True,grav='center',w='match_parent',extra='android:layout_gravity="center"')),
         place((48.5,11.2,90,35.5),right_col(True,icon=(50,42))),
         place(bar((78,761,1836,1056,1915,1916)), week('44',(874-761)/(1056-761),'tetw_today_44',(10,14,9))),
         place((55,60.6,84,75.6),ev2(0,11.5,10,2)), place((55,77.4,84,93.8),ev2(1,11.5,10,2))]
segs=[(1111,1311),(1348,1479),(1515,1646),(1682,1812),(1849,1973)]
ev45=[place((50.5,100*a/2189-0.8,94 if i<4 else 84,100*b/2189+0.8),ev2(i,11,9.5)) for i,(a,b) in enumerate(segs)]
L['45']=[place((4,1,62,30.5),left_col(clock=46)), place((48.5,10.8,90,30.5),right_col(True,icon=(50,42))),
         place(bar((82,758,1613,1046,1696,2189)), week('45',(842-758)/(1046-758),'tetw_today_45',(10,15,9.5))),
         ]+ev45
rows46=[(66.2,69.9),(70.0,73.7),(73.8,77.4)]
ev46=[]
for i,(a,b) in enumerate(rows46):
    ev46.append(place((8.6,a,68.3,b),tv(f'e{i}n',11.5,WHITE,True,extra='android:layout_gravity="center_vertical"')))
    ev46.append(place((70.9,a,94,b),tv(f'e{i}d',10.5,DGOLD,extra='android:layout_gravity="center_vertical"')))
cards=[(76,407),(446,777),(817,1147),(1187,1518)]
L['46']=[place((5,1,62,22.6),left_col(clock=46)), place((48.5,9.8,90,22.6),right_col(True,False,True,icon=(48,40))),
         place(bar((72,611,1522,841,1596,2429)), week('46',(707-611)/(841-611),'tetw_today_46',(10,13,8))),
         ]+ev46+[place((100*a/1596,82.7,100*b/1596,97.1),fc(i)) for i,(a,b) in enumerate(cards)]
for n,ls in L.items():
    open(OUT+f'tet_l{n}.xml','w').write(doc(n,ls))
print('ok')
