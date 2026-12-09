import json, math, sys
def load(id_):
    d=json.load(open('all.geojson'))
    for f in d['features']:
        if f['properties']['id']==id_: return f['geometry']['coordinates']
def proj(coords):
    lat0=sum(c[1] for c in coords)/len(coords); lon0=sum(c[0] for c in coords)/len(coords)
    k=math.cos(math.radians(lat0))
    return [((c[0]-lon0)*111320*k, -(c[1]-lat0)*110540) for c in coords]  # y down
def length(p): return sum(math.dist(p[i],p[(i+1)%len(p)]) for i in range(len(p)))
def resample(p,n):
    L=length(p); out=[]; seg=[(p[i],p[(i+1)%len(p)]) for i in range(len(p))]
    cum=[0]
    for a,b in seg: cum.append(cum[-1]+math.dist(a,b))
    j=0
    for s in range(n):
        t=L*s/n
        while cum[j+1]<t: j+=1
        a,b=seg[j]; f=(t-cum[j])/max(1e-9,cum[j+1]-cum[j])
        out.append((a[0]+(b[0]-a[0])*f,a[1]+(b[1]-a[1])*f))
    return out
def rotate_best(p):
    best=None
    for deg in range(0,180,2):
        r=math.radians(deg); c,s=math.cos(r),math.sin(r)
        q=[(x*c-y*s,x*s+y*c) for x,y in p]
        w=max(x for x,_ in q)-min(x for x,_ in q); h=max(y for _,y in q)-min(y for _,y in q)
        score=abs(w/h-2.2)
        if best is None or score<best[0]: best=(score,deg,q)
    return best[1],best[2]
import json, math, sys
SPECS = {
 'monaco': dict(src='mc-1929', name='GP de Mónaco', country='Mónaco', laps=1, segments=165, start=215, theme='MONACO', waters=[(133,263,'BOTTOM')],
   desc='Callejero junto al puerto: estrecho, lento y con la horquilla más famosa del mundo.',
   corners=[('Sainte Dévote',234,241,2),('Massenet',280,295,1),('Casino',298,304,1),('Mirabeau',317,322,2),
            ('Horquilla',324,335,3),('Portier',340,352,2),
            ('Nouvelle Chicane',106,113,2),('Tabac',131,141,1),('Piscina 1',145,154,1),('Piscina 2',160,169,2),
            ('Rascasse',173,182,2),('Anthony Noghès',185,193,1)]),
 'silverstone': dict(src='gb-1948', name='GP de Silverstone', country='Reino Unido', laps=1, segments=230, start=0, theme='SILVERSTONE',
   desc='Antiguo aeródromo, curvas rápidas y el mítico enlace Maggotts–Becketts–Chapel.',
   corners=[('Abbey',9,18,1),('Village',43,48,1),('The Loop',50,56,2),('Aintree',58,65,1),('Brooklands',108,119,2),
            ('Luffield',134,152,2),('Copse',174,180,1),('Maggotts',184,191,1),('Becketts',198,204,2),('Chapel',206,221,1),
            ('Stowe',251,260,1),('Vale',262,273,2),('Club',279,290,1)]),
 'madring': dict(src='es-2026', name='GP de Madrid (Madring)', country='España', laps=1, segments=215, start=0, theme='MADRING',
   desc='Semiurbano en IFEMA: rectas rápidas, chicanes y el gran peralte de La Monumental.',
   corners=[('Curva 1',9,12,1),('Curva 2',14,25,2),('Curvas 5-6',72,81,2),('Curvas 7-8',89,99,2),('Curvas 9-10',109,121,1),
            ('La Monumental',124,152,1),('Curva 12',166,172,2),('Curva 13',176,183,1),('Curva 14',186,198,2),
            ('Curva 15',206,210,1),('Curva 16',218,224,1),('Curva 17',227,236,2),('Chicane final',249,262,2),('Última curva',274,280,2)]),
  'jarama': dict(src='es-1967', name='GP del Jarama', country='España', laps=1, segments=165, start=260, theme='JARAMA',
   desc='El clásico madrileño: corto, revirado y lleno de horquillas entre colinas secas.',
   corners=[('Nuvolari',300,310,2),('Curva 2',325,331,1),('Curva 3',340,351,2),('Curva 4',355,362,2),('Curva 5',373,380,1),
            ('Curva 6',123,137,2),('Curva 7',162,169,1),('Curva 8',177,190,2),('Curva 9',203,214,2),('Curva 10',226,234,1)]),
}
N=300
out=[]
for cid,s in SPECS.items():
    p=resample(proj(load(s['src'])),N)
    deg,q=rotate_best(p)
    mx=min(x for x,_ in q); my=min(y for _,y in q); W=max(x for x,_ in q)-mx
    sc=1000/W
    q=[((x-mx)*sc,(y-my)*sc) for x,y in q]
    st=s['start']; q=q[st:]+q[:st]
    pts=', '.join(f'{x:.1f}f, {y:.1f}f' for x,y in q)
    cs=',\n            '.join(f'CornerDef("{n}", {(a-st)%N}, {(b-st)%N}, {k})' for n,a,b,k in s['corners'])
    wl=s.get('waters',[])
    waters=('\n        waters = listOf(' + ', '.join(f'WaterDef({a}, {b}' + (f', Edge.{e})' if e else ')') for a,b,e in wl) + '),') if wl else ''
    out.append(f'''    val {cid.upper()} = CircuitDef(
        id = "{cid}",
        name = "{s['name']}",
        country = "{s['country']}",
        defaultLaps = {s['laps']},
        segments = {s['segments']},
        description = "{s['desc']}",
        theme = Theme.{s['theme']},{waters}
        points = pts(floatArrayOf({pts})),
        corners = listOf(
            {cs},
        ),
    )
''')
src='''package com.rebufo.engine

// GENERADO por tools/gen_circuits.py a partir de f1-circuits (MIT, Tomislav Bacinger),
// geometría real proyectada y girada para pantalla apaisada. No editar a mano los puntos.

internal fun pts(a: FloatArray): List<Pt> = List(a.size / 2) { Pt(a[2 * it].toDouble(), a[2 * it + 1].toDouble()) }

object RealCircuits {
''' + '\n'.join(out) + '}\n'
open(sys.argv[1],'w').write(src)
