// Uso: node docs/casos-calculo.js
// Arma casos inventados, los pasa por el cálculo del prototipo y guarda entrada y resultado en
// calculo/src/test/resources/casos.json. La prueba de Kotlin tiene que dar lo mismo al centavo.
const fs=require('fs');const h=fs.readFileSync(__dirname+'/prototipo.html','utf8');
const f=new Function(h.split('/*CALC*/')[1].split('/*FIN*/')[0]+';return{liquidar,controlar}')();
let x=20261229;const az=()=>(x=(x*1103515245+12345)%2147483648)/2147483648,ent=(a,b)=>a+Math.floor(az()*(b-a+1)),de=l=>l[ent(0,l.length-1)];
const hora=m=>String(Math.floor(m/60)).padStart(2,'0')+':'+String(m%60).padStart(2,'0');
const casos=[];
for(let n=0;n<300;n++){
  const fer={};for(const d of [7,8,25])if(az()<.7)fer['2026-12-'+String(d).padStart(2,'0')]={n:'x',...(d===7?{puente:1}:{})};
  const c={valores:[{desde:'2026-11-01',valor:de([4447.11,4918.66,5300,6123.45])},...(az()<.4?[{desde:'2026-12-'+String(ent(1,20)).padStart(2,'0'),valor:de([4518.27,4997.36,5600.5,6500])}]:[])],
    ingreso:`${ent(2015,2026)}-${String(ent(1,12)).padStart(2,'0')}-${String(ent(1,28)).padStart(2,'0')}`,antPct:de([1,1,1,1.5]),
    viaTipo:de(['pct','pct','dia']),via:de([0,8,11,12.5]),viaMonto:de([0,500,1250.75]),redondeo:de(['cercana','cercana','abajo','exacto']),fer,
    recFer:de([100,100,50]),recDom:de([100,100,75]),ext:de([50,50,100]),tope:de([8,8,6]),baseRec:az()<.7,pagaFer:de([100,100,50]),pagaEnf:de([100,100,75]),unica:de([0,0,25000])};
  const dias=[];
  for(let d=1;d<=31;d++){if(az()<.45)continue;const ff='2026-12-'+String(d).padStart(2,'0'),r=az();
    if(r<.75){const e=ent(360,600),s=e+ent(30,660),t=[[hora(e),az()<.06?'':hora(Math.min(s,1380))]];
      if(t[0][1]&&az()<.15&&s<1200){const e2=Math.min(s,1380)+ent(20,90);if(e2<1380)t.push([hora(e2),hora(Math.min(1439,e2+ent(30,180)))])}
      dias.push({f:ff,tipo:'trabajo',t})}
    else dias.push({f:ff,tipo:de(['feriado','enferma','vacaciones','novino','habitual']),h:de([0,4,4.5,5,8])})}
  casos.push({c,dias,r:f.liquidar(dias,c,'2026-12-31')});
}
const nov={generales:[4170.52,4447.11],cuidado:[4447.11,4918.66],especificas:[4695.59,5093.82],supervision:[4923.44,5339.08],caseros:[null,4447.11]};
const dic={generales:[4237.25,4518.27],cuidado:[4518.27,4997.36],especificas:[4770.72,5175.33],supervision:[5002.21,5424.5],caseros:[null,4518.27]};
const cl=o=>JSON.parse(JSON.stringify(o)),inv=e=>Object.fromEntries(Object.entries(e).map(([k,[a,b]])=>[k,k==='caseros'?[a,b]:[b,a]]));
const var_=(n,g)=>{const e=cl(dic);g(e);return[n,e]};
const escalas=[['diciembre tal cual',dic],['columnas invertidas',inv(dic)],var_('falta una categoría',e=>{delete e.supervision}),var_('un valor en cero',e=>{e.cuidado[0]=0}),
  var_('baja un valor',e=>{e.especificas[0]=4600}),var_('aumento de 20%',e=>{for(const k in e)e[k]=e[k].map(v=>v&&Math.round(v*118)/100)}),
  var_('una categoría sube mucho más',e=>{e.supervision=[5300,5700]}),var_('no coinciden los tres iguales',e=>{e.caseros[1]=4600}),['la misma de noviembre',nov]]
  .flatMap(([n,e])=>[['2026-12',8],['2026-11',8],['2026-12',1]].map(([mes,tope])=>({n,e,mes,tope,r:f.controlar(e,nov,mes,'2026-12',tope)})));
fs.writeFileSync(__dirname+'/../calculo/src/test/resources/casos.json',JSON.stringify({nov,casos,escalas}));
console.log(casos.length+' liquidaciones y '+escalas.length+' controles de escala');
