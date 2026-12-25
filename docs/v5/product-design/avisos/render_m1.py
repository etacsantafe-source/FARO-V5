from PIL import Image,ImageDraw,ImageFont
from pathlib import Path
S=2;W,H=390,844;p=Path(__file__).parent
fontdir=Path('/usr/share/fonts/truetype/dejavu')
def draw(theme,denied=False):
 c= {'page':'#FAF8FC','end':'#F2EDF8','ink':'#221E27','muted':'#544C5B','card':'#FFFFFF','cardend':'#F8F4FD','elev':'#F1E8FD','low':'#F6F2F8','primary':'#60438F','pc':'#EDE2FC','selected':'#E9D9FC','selectedink':'#2C1950','outline':'#DED4E8','feature':'#CBB8E5','attention':'#805500','unknown':'#736B79'} if theme=='light' else {'page':'#141217','end':'#21192C','ink':'#F1EDF4','muted':'#D1CBD7','card':'#241F2C','cardend':'#211B2A','elev':'#30253C','low':'#1B191E','primary':'#D0B9FF','pc':'#382A50','selected':'#C4A0FA','selectedink':'#20132D','outline':'#42394E','feature':'#66537E','attention':'#F5C66A','unknown':'#A6A0AD'}
 im=Image.new('RGB',(W*S,H*S),c['page']);d=ImageDraw.Draw(im)
 def sc(x):return int(x*S)
 def box(x,y,w,h,r,fill,outline=None):d.rounded_rectangle((sc(x),sc(y),sc(x+w),sc(y+h)),radius=sc(r),fill=fill,outline=outline,width=S)
 def text(x,y,t,size=14,color='ink',bold=False):
  f=ImageFont.truetype(str(fontdir/('DejaVuSans-Bold.ttf' if bold else 'DejaVuSans.ttf')),sc(size));d.text((sc(x),sc(y)),t,font=f,fill=c.get(color,color),anchor='lt')
 def centered(x,y,t,size=14,color='ink',bold=False):
  f=ImageFont.truetype(str(fontdir/('DejaVuSans-Bold.ttf' if bold else 'DejaVuSans.ttf')),sc(size));d.text((sc(x),sc(y)),t,font=f,fill=c.get(color,color),anchor='mt')
 def line(points,color='muted',width=1.6):d.line([(sc(x),sc(y)) for x,y in points],fill=c.get(color,color),width=sc(width),joint='curve')
 def dot(x,y,color):d.ellipse((sc(x),sc(y),sc(x+8),sc(y+8)),fill=c[color])
 text(18,15,'14:22',11,'muted',True);text(334,15,'▰ ▮',11,'muted')
 line([(28,49),(20,57),(28,65)],'ink',2);text(48,47,'Avisos',22,'ink',True)
 # bell icon
 line([(350,63),(350,54),(354,48),(361,48),(365,54),(365,63),(370,67),(345,67),(350,63)],'primary',1.7);line([(355,72),(360,72)],'primary',1.7)
 line([(0,79),(390,79)],'outline',1)
 text(18,95,'BOCETO DEV · DATOS FICTICIOS',10,'primary',True)
 text(18,119,'Tu bandeja de avisos',23,'ink',True)
 text(18,153,'Lo que FARO necesita comunicarte,',13,'muted');text(18,171,'en un solo lugar.',13,'muted')
 if denied:
  box(16,207,358,194,16,c['card'],c['feature']);dot(32,226,'unknown');text(46,223,'Sin consulta autorizada',12,'unknown',True)
  text(32,252,'No se consultaron avisos',17,'ink',True);text(32,283,'Esto no significa que no haya avisos',12,'muted');text(32,302,'pendientes.',12,'muted')
  box(32,336,326,44,22,c['pc'],c['feature']);centered(195,348,'Consultar avisos',14,'primary',True)
 else:
  box(16,207,358,144,16,c['elev'],c['feature']);text(32,224,'Resumen local',15,'ink',True)
  text(32,250,'2',31,'ink',True);text(212,250,'1',31,'ink',True);dot(33,292,'attention');text(46,288,'Requieren atención',11,'muted');dot(213,292,'primary');text(226,288,'Informativos',11,'muted')
  line([(32,313),(358,313)],'outline',1);text(32,326,'Cobertura completa de la fuente autorizada.',11,'muted')
  for x,w,t,sel in [(16,111,'Todos',True),(134,118,'Atención',False),(259,115,'Informativos',False)]:
   box(x,366,w,44,18,c['selected'] if sel else c['low'],c['selected'] if sel else c['outline']);centered(x+w/2,381,t,12,'selectedink' if sel else 'ink',True)
  text(18,427,'Avisos abiertos',15,'ink',True);text(244,428,'Ver resumen local',12,'primary',True)
  rows=[('attention','Requiere atención','Revisá un pendiente que requiere','atención.','Ejemplo · sin acción automática'),('attention','Requiere atención','Aviso privado','','Contenido sensible protegido'),('primary','Informativo','Hay una actualización informativa','','Aviso de ejemplo')]
  y=455
  for color,label,a,b,desc in rows:
   h=99 if b else 82;box(16,y,358,h,16,c['card'],c['outline']);dot(32,y+15,color);text(46,y+12,label,11,color,True);text(32,y+33,a,14,'ink',True)
   if b:text(32,y+51,b,14,'ink',True)
   text(32,y+(74 if b else 58),desc,11,'muted');y+=h+9
  text(18,752,'Sólo lectura · no marca avisos como vistos.',11,'muted')
 # nav bar
 box(0,782,390,62,0,c['low']);line([(0,782),(390,782)],'outline',1)
 for x,label in [(49,'Inicio'),(146,'Chat'),(244,'Finanzas'),(341,'Más')]:
  if label=='Más':box(x-25,789,50,28,14,c['pc'])
  col='primary' if label=='Más' else 'muted'
  if label=='Inicio':line([(x-11,806),(x,795),(x+11,806),(x+8,806),(x+8,815),(x+2,815),(x+2,808),(x-2,808),(x-2,815),(x-8,815),(x-8,806),(x-11,806)],col)
  elif label=='Chat':line([(x-10,795),(x+10,795),(x+10,809),(x,809),(x-6,814),(x-6,809),(x-10,809),(x-10,795)],col)
  elif label=='Finanzas':line([(x-11,797),(x+11,797),(x+11,812),(x-11,812),(x-11,797),(x-11,802),(x+11,802)],col)
  else:
   for a in (798,804,810):line([(x-10,a),(x+10,a)],col)
  centered(x,824,label,10,col,label=='Más')
 return im
light=draw('light');dark=draw('dark');denied=draw('light',True)
for name,im in [('light',light),('dark',dark),('denegado',denied)]:im.save(p/f'FARO_Avisos_M1_{name}.png',optimize=True)
board=Image.new('RGB',(light.width*2,light.height),'white');board.paste(light,(0,0));board.paste(dark,(light.width,0));board.save(p/'FARO_Avisos_M1_comparacion.png',optimize=True)
