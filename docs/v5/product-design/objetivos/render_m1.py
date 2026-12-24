from PIL import Image, ImageDraw, ImageFont
from pathlib import Path
S=2; W,H=390,844
REG='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'; BOLD='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
themes={'dark':('#141217','#211a28','#241f2c','#42394e','#f1edf4','#d1cbd7','#d0b9ff','#382a50','#f5c66a','#a7dbb6','#ffb4ab','#a6a0ad'),'light':('#faf8fc','#f4eff8','#ffffff','#ded4e8','#221e27','#544c5b','#60438f','#ede2fc','#805500','#28673e','#b3261e','#736b79')}
def screen(theme,detail):
 bg,surf,card,line,ink,muted,acc,fill,amber,green,red,gray=themes[theme]
 im=Image.new('RGB',(W*S,H*S),bg);d=ImageDraw.Draw(im)
 def rect(x,y,w,h,fc,outline=None,r=0):
  d.rounded_rectangle((x*S,y*S,(x+w)*S,(y+h)*S),radius=r*S,fill=fc,outline=outline,width=S if outline else 0)
 def t(x,y,label,size=14,color=ink,bold=False,anchor=None):
  d.text((x*S,y*S),label,font=ImageFont.truetype(BOLD if bold else REG,int(size*S)),fill=color,anchor=anchor)
 def btn(x,y,w,h,label,primary=False):
  rect(x,y,w,h,fill if primary else surf,acc if primary else line,24);t(x+w/2,y+h/2,label,13,acc,True,'mm')
 def dot(x,y,color):
  d.ellipse((x*S,y*S,(x+9)*S,(y+9)*S),fill=color)
 def bar(x,y,w,progress):
  rect(x,y,w,7,line,None,3);rect(x,y,w*progress,7,acc,None,3)
 def ico(x,y,kind,color):
  def ln(ps):d.line([(a*S,b*S) for a,b in ps],fill=color,width=2*S,joint='curve')
  if kind=='home':ln([(x-9,y),(x,y-8),(x+9,y),(x+6,y),(x+6,y+9),(x-6,y+9),(x-6,y),(x-9,y)])
  if kind=='chat':ln([(x-9,y-8),(x+9,y-8),(x+9,y+5),(x-2,y+5),(x-7,y+10),(x-7,y+5),(x-9,y+5),(x-9,y-8)])
  if kind=='wallet':ln([(x-9,y-8),(x+6,y-8),(x+6,y+8),(x-9,y+8),(x-9,y-8)]);ln([(x+1,y-3),(x+10,y-3),(x+10,y+3),(x+1,y+3),(x+1,y-3)])
  if kind=='more':
   for yy in [-6,0,6]:ln([(x-9,y+yy),(x+9,y+yy)])
 t(20,13,'10:30',13,muted,True);t(370,13,'▰',13,muted,False,'ra')
 ico(29,57,'more',muted);t(57,41,'Objetivos',26,ink,True);t(357,56,'◐',20,muted,False,'mm')
 t(19,87,'PROPUESTA M1 · DATOS FICTICIOS',10,gray,True)
 if not detail:
  t(19,113,'Tus objetivos, un paso a la vez.',14,muted)
  rect(19,145,352,92,fill,line,16);t(33,155,'Tu panorama',12,muted)
  for i,(v,lab) in enumerate([('2','En curso'),('1','Planificado'),('1','Completado')]):
   x=34+i*117;t(x,175,v,24,ink,True);t(x,207,lab,11,muted)
   if i<2:d.line(((x+105)*S,174*S,(x+105)*S,216*S),fill=line,width=S)
  btn(19,248,352,42,'+ Nuevo objetivo',True)
  for i,(lab,sel) in enumerate([('Todos',True),('En curso',False),('Planificados',False),('Completados',False)]):
   widths=[65,87,97,85];x=19+sum(widths[:i])+i*6;rect(x,301,widths[i],40,fill if sel else surf,acc if sel else line,18);t(x+widths[i]/2,321,lab,10,acc if sel else ink,sel,'mm')
  rows=[('Fondo para vacaciones','Activo · 31 mar 2027','Prioridad alta',red,'$ 120.000 / $ 300.000 ARS','40%',.4,'Registrar el próximo ahorro'),('Leer 12 libros','Activo · 30 jun 2027','Prioridad normal',amber,'7 / 12 libros','58%',7/12,'Elegir el siguiente libro'),('Organizar el taller','Planificado · Sin fecha','Prioridad baja',green,None,None,None,'Definir el primer paso')]
  for i,(title,meta,prior,col,val,pct,frac,nxt) in enumerate(rows):
   y=354+i*129;rect(19,y,352,119,card,line,16);t(33,y+10,title,15,ink,True);t(352,y+23,'›',20,acc,False,'mm');t(33,y+34,meta,11,muted);dot(33,y+53,col);t(48,y+50,prior,11,muted)
   if frac is not None:
    t(33,y+70,val,11,ink,True);t(354,y+70,pct,12,acc,True,'ra');bar(33,y+89,323,frac)
   else:t(33,y+70,'Sin meta cuantitativa',12,gray)
   t(33,y+102,'Próximo: '+nxt,10,acc)
 else:
  t(19,113,'‹ Todos los objetivos',13,acc,True);rect(19,141,352,174,card,line,16)
  t(33,155,'Fondo para vacaciones',19,ink,True);t(33,182,'Activo  ·  31 mar 2027',12,muted);dot(33,205,red);t(48,201,'Prioridad alta',12,muted)
  t(33,224,'40%',31,ink,True);t(354,244,'Avance registrado',11,muted,False,'ra');bar(33,266,323,.4);t(33,280,'$ 120.000 de $ 300.000 ARS',12,ink,True)
  btn(19,327,224,47,'Registrar avance',True);btn(251,327,120,47,'Editar')
  t(19,387,'Próximo paso',13,muted,True);rect(19,407,352,72,fill,line,16)
  t(33,419,'Registrar el próximo ahorro',14,ink,True);t(33,443,'Plan registrado · no automático',11,muted);t(354,449,'›',19,acc,False,'mm')
  t(19,492,'Plan de acción',14,ink,True);rect(19,514,352,105,card,line,16)
  for i,(label,check) in enumerate([('Definir presupuesto',True),('Registrar próximo ahorro',False),('Revisar el presupuesto',False)]):
   y=524+i*31;t(33,y,'✓' if check else '○',14,green if check else acc,True);t(56,y+1,label,12,ink)
   if i<2:d.line((33*S,(y+24)*S,354*S,(y+24)*S),fill=line,width=S)
  t(19,632,'Historial',14,ink,True);rect(19,654,352,46,card,line,13);t(33,665,'Última medición · $ 120.000 ARS',12,muted,True)
  btn(19,711,352,39,'Consultar en Chat',True)
 rect(0,761,390,83,surf,line)
 for x,lab,kind in [(49,'Inicio','home'),(146,'Chat','chat'),(244,'Finanzas','wallet'),(341,'Más','more')]:
  if kind=='more':rect(x-19,772,38,29,fill,None,15)
  ico(x,786,kind,acc if kind=='more' else muted);t(x,813,lab,11,acc if kind=='more' else muted,kind=='more','mm')
 return im
p=Path(__file__).parent
for theme in themes:
 for detail,typ in [(False,'portada'),(True,'detalle')]:
  screen(theme,detail).save(p/f'FARO_Objetivos_M1_{typ}_{theme}.png')
