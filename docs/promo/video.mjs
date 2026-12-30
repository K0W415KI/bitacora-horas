// Arma docs/promo/video.mp4 (vertical, 15 s, sin sonido).  node docs/promo/video.mjs   (necesita playwright y ffmpeg)
import { createRequire } from 'module'; import fs from 'fs'; import path from 'path'; import { spawn } from 'child_process'; import { fileURLToPath } from 'url'
const { chromium } = createRequire(import.meta.url)('playwright')
const aca = path.dirname(fileURLToPath(import.meta.url)), raiz = path.join(aca, '../..'), FPS = 24, DUR = 15
const datos = (f, t) => `data:${t};base64,` + fs.readFileSync(path.join(raiz, f)).toString('base64')
const svg = fs.readFileSync(path.join(raiz, 'docs/index.html'), 'utf8').match(/<svg viewBox="0 0 360 214"[\s\S]*?<\/svg>/)[0]
const html = `<style>@font-face{font-family:R;src:url(${datos('docs/sitio/rubik.woff2', 'font/woff2')});font-weight:300 900}*{box-sizing:border-box;margin:0}
body{width:720px;height:1280px;overflow:hidden;font-family:R;color:#3a150b;position:relative}.c{position:absolute;inset:0}
h1{position:absolute;left:52px;right:52px;top:170px;font-size:66px;line-height:1.06;font-weight:700;letter-spacing:-.02em}
#piso{position:absolute;left:0;right:0;bottom:0;height:350px}#dib{position:absolute;left:-20px;width:760px;bottom:318px}#dib svg{width:100%;display:block}
#bot{position:absolute;left:110px;right:110px;bottom:150px;height:120px;border-radius:32px;display:grid;place-items:center;font-size:44px;font-weight:700}
#dedo{position:absolute;left:400px;bottom:120px;width:90px;height:90px;border-radius:50%;background:#ffd768;opacity:0}
.tel{position:absolute;left:150px;width:420px;border:11px solid #06181a;border-radius:46px;overflow:hidden;top:430px}.tel img{width:100%;display:block}</style>
<div class="c" id="a"><div id="piso"></div><div id="dib">${svg}</div><h1 id="t"></h1><div id="bot"></div><div id="dedo"></div></div>
<div class="c" id="b" style="background:#ffd768;color:#3b2a00"><h1>Cuánto va el mes, y de dónde sale</h1><div class="tel"><img src="${datos('docs/pantallas/p1-principal.png', 'image/png')}"></div></div>
<div class="c" id="d" style="background:#0b3f45;color:#fff"><h1 style="top:330px">Los datos quedan en los dos teléfonos</h1><p style="position:absolute;left:52px;right:52px;top:580px;font-size:36px;line-height:1.35">Sin cuentas ni servidor propio.</p></div>
<div class="c" id="e" style="background:#f7bda9"><h1 style="top:300px;font-size:84px">Bitácora<br>de horas</h1><p style="position:absolute;left:52px;right:52px;top:520px;font-size:36px;line-height:1.35">Gratis, para Android. En prueba.<br><b>github.com/K0W415KI/<br>bitacora-horas</b></p><p style="position:absolute;left:52px;right:52px;bottom:230px;font-size:25px;line-height:1.4">El cálculo es orientativo. La app no pertenece a ARCA ni al Estado.</p></div>
<script>const $=i=>document.getElementById(i),k=(t,a,b)=>{t=Math.max(0,Math.min(1,(t-a)/(b-a)));return t*t*(3-2*t)},mez=(x,y,p)=>'rgb('+x.map((v,i)=>Math.round(v+(y[i]-v)*p))+')'
const hoja=document.querySelector('.hoja'),ab=document.querySelector('.abierta'),vid=document.querySelector('.vid');hoja.style.transformBox='fill-box';hoja.style.transformOrigin='100% 50%'
window.cuadro=t=>{const p=k(t,3.1,3.45)*(1-k(t,6.1,6.45)),n=t<2.2?0:t<5?1:t<6.3?2:3
$('t').textContent=['¿Cuántas horas fueron este mes?','Un toque al llegar','Otro al irse','08:00 a 12:30. Son 4 h 30 min.'][n]
$('a').style.background=mez([247,189,169],[11,63,69],p);$('a').style.color=mez([58,21,11],[255,255,255],p);$('piso').style.background=mez([226,150,126],[7,41,45],p)
hoja.style.transform='scaleX('+(1-p)+')';ab.style.opacity=p>.6?(p-.6)/.4:0;vid.style.fill=mez([156,207,211],[255,243,207],p)
const d=p>.5;$('bot').textContent=d?'Me voy':'Llegué';$('bot').style.background=d?'#fff':'#0b4f56';$('bot').style.color=d?'#0b3f45':'#fff';$('bot').style.opacity=t<2.2?k(t,1.9,2.2):1-k(t,6.3,6.5)
const toque=Math.max(k(t,2.75,2.95)*(1-k(t,3.15,3.35)),k(t,5.75,5.95)*(1-k(t,6.15,6.35)));$('dedo').style.opacity=toque*.85;$('dedo').style.transform='scale('+(1.4-.4*toque)+')'
const sube=(i,a)=>$(i).style.transform='translateY('+(1-k(t,a,a+.35))*1280+'px)';sube('b',7.8);sube('d',10.3);sube('e',12.4)}</script>`
const nav = await chromium.launch(), N = FPS * DUR, partes = 4, cuadros = []
await Promise.all([...Array(partes).keys()].map(async j => { const p = await nav.newPage({ viewport: { width: 720, height: 1280 }, deviceScaleFactor: 1.5 }); await p.setContent(html); await p.evaluate(() => document.fonts.ready); await p.waitForTimeout(200)
  for (let i = j; i < N; i += partes) { await p.evaluate(t => cuadro(t), i / FPS); cuadros[i] = await p.screenshot({ type: 'jpeg', quality: 93 }) } }))
await nav.close()
const f = spawn(process.env.FFMPEG || 'ffmpeg', ['-y', '-loglevel', 'error', '-f', 'image2pipe', '-framerate', FPS, '-c:v', 'mjpeg', '-i', '-', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-crf', 20, '-movflags', '+faststart', path.join(aca, 'video.mp4')], { stdio: ['pipe', 'inherit', 'inherit'] })
const fin = new Promise(r => f.on('close', r)); for (const c of cuadros) if (!f.stdin.write(c)) await new Promise(r => f.stdin.once('drain', r)); f.stdin.end(); console.log('ffmpeg', await fin)
