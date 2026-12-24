from PIL import Image,ImageDraw,ImageFont
from pathlib import Path
S=2;W,H=390,844
REG='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
BOLD='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
themes={'dark':('#141217','#1d1923','#251f2d','#403647','#f1edf4','#bdb2c6','#d0b9ff','#39294e','#f5c66a','#a7dbb6'),'light':('#faf8fc','#f4eff8','#ffffff','#e0d6e7','#221e27','#61576b','#60438f','#eee4ff','#805500','#28673e')}
def screen(theme,detail):
 bg,surf,card,line,ink,muted,acc,fill,amber,green=themes[theme]
 red='#ff9a99' if theme=='dark' else '#b42329'
 im=Image.new('RGB',(W*S,H*S),bg);d=ImageDraw.Draw(im)
 def rect(x,y,w,h,fc,outline=None,r=0):
  d.rounded_rectangle((x*S,y*S,(x+w)*S,(y+h)*S),radius=r*S,fill=fc,outline=outline,width=S if outline else 0)
 def t(x,y,label,size=14,color=ink,bold=False,anchor=None):
  d.text((x*S,y*S),label,font=ImageFont.truetype(BOLD if bold else REG,int(size*S)),fill=color,anchor=anchor)
 def btn(x,y,w,h,label,primary=False):
  rect(x,y,w,h,fill if primary else surf,fill if primary else line,24);t(x+w/2,y+h/2,label,13,acc,True,'mm')
 def ico(x,y,kind,color):
  def ln(ps):d.line([(a*S,b*S) for a,b in ps],fill=color,width=2*S,joint='curve')
  if kind=='home':ln([(x-9,y),(x,y-8),(x+9,y),(x+6,y),(x+6,y+9),(x-6,y+9),(x-6,y),(x-9,y)])
  if kind=='chat':ln([(x-9,y-8),(x+9,y-8),(x+9,y+5),(x-2,y+5),(x-7,y+10),(x-7,y+5),(x-9,y+5),(x-9,y-8)])
  if kind=='wallet':ln([(x-9,y-8),(x+6,y-8),(x+6,y+8),(x-9,y+8),(x-9,y-8)]);ln([(x+1,y-3),(x+10,y-3),(x+10,y+3),(x+1,y+3),(x+1,y-3)])
  if kind=='more':
   for yy in [-6,0,6]:ln([(x-9,y+yy),(x+9,y+yy)])
 t(20,14,'8:30',13,muted,True);t(370,14,'▰',13,muted,False,'ra')
 ico(29,63,'more',muted);t(58,47,'FARO',24,ink,True);t(359,63,'◐',22,muted,False,'mm')
 t(19,90,'BOCETO M2 · DATOS SINTÉTICOS',10,muted,True)
 if not detail:
  t(19,123,'Asuntos',29,ink,True);t(19,161,'Seguimiento de lo que importa.',12,muted)
  btn(253,119,118,47,'+ Nuevo asunto',True)
  rect(19,192,352,99,surf,line,18);t(34,205,'Asuntos abiertos',13,muted);t(33,224,'3',29,ink,True);t(34,266,'1 alta · 1 normal · 1 baja',11,muted)
  for j,(lab,sel) in enumerate([('Pendientes',True),('Resueltos',False),('Todos',False)]):
   x=19+j*119;rect(x,307,113,46,fill if sel else surf,acc if sel else line,23);t(x+56.5,330,lab,12,acc if sel else ink,sel,'mm')
  rows=[('Reclamo de una compra','Vence 26 dic','En espera · Prioridad alta',red),('Documentación pendiente','Vence 29 dic','En curso · Prioridad normal',amber),('Revisión del vehículo','Sin vencimiento','Abierto · Prioridad baja',green)]
  for k,(title,date,status,co) in enumerate(rows):
   y=369+k*102;rect(19,y,352,92,card,line,16)
   d.ellipse(((34)*S,(y+14)*S,48*S,(y+28)*S),fill=co)
   t(59,y+12,title,14,ink,True);t(59,y+36,date,12,muted);t(59,y+58,status,11,muted,True);t(351,y+47,'›',19,muted,False,'mm')
  t(20,688,'Prioridad registrada, no deducida por la fecha.',10,muted)
 else:
  t(19,124,'‹ Asuntos',14,acc,True);t(19,165,'Reclamo de una',24,ink,True);t(19,196,'compra',24,ink,True)
  t(19,235,'Esperando respuesta del comercio.',12,muted);t(19,254,'Revisar si llega una solución.',12,muted)
  rect(19,288,352,163,card,line,16)
  t(34,301,'Estado · prioridad',11,muted);t(34,320,'En espera ·',15,ink,True);d.ellipse((138*S,324*S,150*S,336*S),fill=red);t(157,320,'Prioridad alta',14,ink,True)
  t(34,353,'Fecha límite',11,muted);t(34,371,'26 dic',15,ink,True)
  t(34,407,'Próxima revisión',11,muted);t(34,425,'27 dic',15,ink,True)
  t(19,475,'Historial',16,ink,True);rect(19,505,352,48,surf,line,14);t(34,520,'Estado cambiado a En espera · 24 dic',11,muted)
  t(19,573,'Acciones',16,ink,True);btn(19,603,352,48,'Consultar en Chat',True);btn(19,661,169,48,'Editar');btn(198,661,173,48,'Cambiar estado')
  t(19,726,'Toda modificación requiere Review.',11,muted)
 rect(0,761,390,83,surf,line)
 for x,lab,kind in [(49,'Inicio','home'),(146,'Chat','chat'),(244,'Finanzas','wallet'),(341,'Más','more')]:
  if kind=='more':rect(x-19,772,38,29,fill,None,15)
  ico(x,786,kind,acc if kind=='more' else muted);t(x,813,lab,11,acc if kind=='more' else muted,kind=='more','mm')
 return im
for theme in themes:
 images=[screen(theme,False),screen(theme,True)]
 canvas=Image.new('RGB',(W*S*2+24,H*S),'#302b37')
 for x,img in zip((0,W*S+24),images):canvas.paste(img,(x,0))
 canvas.save('FARO_Asuntos_M2_'+theme+'.png')
