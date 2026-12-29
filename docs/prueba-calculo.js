// Uso: node docs/prueba-calculo.js   (solo casos inventados)
const fs=require('fs');const h=fs.readFileSync(__dirname+'/prototipo.html','utf8');
const f=new Function(h.split('/*CALC*/')[1].split('/*FIN*/')[0]+';return{liquidar,aniosAl,controlar}')();
const c=v=>({valores:[{desde:'2026-01-01',valor:v}],ingreso:'2023-03-01',antPct:1,viaTipo:'pct',via:8,redondeo:'cercana',fer:{},recFer:100,recDom:100,ext:50,tope:8,baseRec:true,pagaFer:100,pagaEnf:100});
let mal=0;const t=(n,a,b,e=.011)=>{const ok=Math.abs(a-b)<=e;if(!ok)mal++;console.log(ok?'bien':'MAL',n,a,b)};
t('antigüedad antes del aniversario',f.aniosAl('2023-03-01','2027-02-28'),3);t('antigüedad en el aniversario',f.aniosAl('2023-03-01','2027-03-31'),4);
const k={...c(1000),via:0,ingreso:'2026-12-01'},L=(d,x={})=>f.liquidar(d,{...k,...x},'2026-12-31').total;
t('feriado trabajado',L([{f:'2026-12-08',tipo:'trabajo',t:[['08:00','12:00']]}],{fer:{'2026-12-08':{n:'x'}}}),8000);
t('puente sin recargo',L([{f:'2026-12-07',tipo:'trabajo',t:[['08:00','12:00']]}],{fer:{'2026-12-07':{n:'x',puente:1}}}),4000);
t('extra 10 h',L([{f:'2026-12-09',tipo:'trabajo',t:[['08:00','18:00']]}]),11000);
t('sabado 9 a 15',L([{f:'2026-12-12',tipo:'trabajo',t:[['09:00','15:00']]}]),8000);
t('domingo',L([{f:'2026-12-13',tipo:'trabajo',t:[['09:00','13:00']]}]),8000);
t('viatico por jornada',L([{f:'2026-12-09',tipo:'trabajo',t:[['08:00','12:00']]}],{viaTipo:'dia',viaMonto:500}),4500);
process.exit(mal?1:0)
