/* Pogoda dla seniora – samodzielna apka (wycięty moduł Pogoda, uproszczony i powiększony).
   Prognoza: Open-Meteo (użytek niekomercyjny), radar: RainViewer, satelita: EUMETSAT, mapa: OpenStreetMap + Leaflet 1.9.4 (BSD-2).
   Do serwisów idą tylko współrzędne wybranej miejscowości. Wszystko zapisane tylko w telefonie. */
(function(){
"use strict";
const $=i=>document.getElementById(i);
const KLUCZ="pogoda_ust", KCACHE="pogoda_cache";
const PRESETY=[["Bydgoszcz",53.1235,18.0084],["Toruń",53.0138,18.5984],["Inowrocław",52.7976,18.2610],["Grudziądz",53.4837,18.7536],["Świecie",53.4095,18.4479],["Nakło nad Notecią",53.1420,17.6007],["Koronowo",53.3137,17.9365],["Solec Kujawski",53.0839,18.2290],["Chełmno",53.3486,18.4256],["Białe Błota",53.0950,17.9180],["Włocławek",52.6483,19.0677],["Gdańsk",54.3520,18.6466],["Poznań",52.4064,16.9252],["Warszawa",52.2297,21.0122]];
let C={}; try{ C=JSON.parse(localStorage.getItem(KLUCZ)||"{}")||{}; }catch(e){ C={}; }
if(!C.wyb) C.wyb={n:"Bydgoszcz",lat:53.1235,lon:18.0084};
if(!Array.isArray(C.moje)) C.moje=[];
if(!C.warstwa) C.warstwa="radar";
if(!C.r) C.r=1;
const zapisz=()=>{ try{ localStorage.setItem(KLUCZ,JSON.stringify(C)); }catch(e){} };
const r4=x=>Math.round(x*1e4)/1e4;
const ESC=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const A=window.Android||null;   // most do telefonu (mowa, ekran) – w przeglądarce brak
let dymT=0; function dymek(t){ const d=$("dymek"); d.textContent=t; d.hidden=false; clearTimeout(dymT); dymT=setTimeout(()=>d.hidden=true,3500); }

/* ================= IKONY (cienkie linie, neon) ================= */
const S=(b,vb)=>`<svg viewBox="${vb||"0 0 64 64"}" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${b}</svg>`;
const CH="M18 46h28a10 10 0 0 0 1.2-19.93A14 14 0 0 0 20 26.5 10 10 0 0 0 18 46z";
const CHm="M22 44h22a8 8 0 0 0 1-15.94A11 11 0 0 0 24 28a8 8 0 0 0-2 16z";
const SLONCE=(cx,cy,r)=>{ let s=`<circle cx="${cx}" cy="${cy}" r="${r}"/>`; for(let i=0;i<8;i++){ const a=i*Math.PI/4, x1=cx+Math.cos(a)*(r+5), y1=cy+Math.sin(a)*(r+5), x2=cx+Math.cos(a)*(r+10), y2=cy+Math.sin(a)*(r+10); s+=`<path d="M${x1.toFixed(1)} ${y1.toFixed(1)}L${x2.toFixed(1)} ${y2.toFixed(1)}"/>`; } return s; };
const KSIEZYC=(dx,dy,k)=>`<path transform="translate(${dx||0} ${dy||0}) scale(${k||1})" d="M40 14a18 18 0 1 0 12 30A15 15 0 0 1 40 14z"/>`;
const KROPLE=n=>[[24,52],[34,54],[44,52]].slice(0,n).map(([x,y])=>`<path d="M${x} ${y}l-3 7"/>`).join("");
const PLATKI=`<path d="M24 52v8M20 56h8M40 52v8M36 56h8"/>`;
const IK={
 slonce:S(SLONCE(32,32,11)), ksiezyc:S(KSIEZYC(-6,0)),
 malo:S(SLONCE(24,22,8)+`<path fill="#03050c" d="${CHm}" transform="translate(4 6)"/>`), maloN:S(KSIEZYC(-14,-6,.8)+`<path fill="#03050c" d="${CHm}" transform="translate(4 6)"/>`),
 chmura:S(`<path d="${CH}" transform="translate(0 2)"/>`),
 mgla:S(`<path d="M12 24h40M8 32h48M14 40h36M10 48h44"/>`),
 mzawka:S(`<path d="${CH}" transform="translate(0 -6)"/><path d="M24 48v3M34 50v3M44 48v3"/>`),
 deszcz:S(`<path d="${CH}" transform="translate(0 -6)"/>`+KROPLE(3)),
 ulewa:S(`<path d="${CH}" transform="translate(0 -8)"/><path d="M22 46l-4 10M32 46l-4 10M42 46l-4 10M27 52l-3 7M37 52l-3 7"/>`),
 snieg:S(`<path d="${CH}" transform="translate(0 -6)"/>`+PLATKI),
 lod:S(`<path d="${CH}" transform="translate(0 -6)"/><path d="M24 50l-3 7"/><path d="M40 52v8M36 56h8"/>`),
 burza:S(`<path d="${CH}" transform="translate(0 -6)"/><path d="M34 42l-7 10h8l-6 10"/>`),
 /* małe ikony */
 wiatr:S(`<path d="M8 24h30a7 7 0 1 0-7-7M8 34h42a7 7 0 1 1-7 7M8 44h20"/>`),
 kropla:S(`<path d="M32 8C24 20 16 28 16 38a16 16 0 0 0 32 0C48 28 40 20 32 8z"/>`),
 parasol:S(`<path d="M8 32a24 24 0 0 1 48 0zM32 32v18a5 5 0 0 1-10 0M32 8v2"/>`),
 cisn:S(`<circle cx="32" cy="34" r="22"/><path d="M32 34l10-10M14 34h4M46 34h4M32 16v4"/>`),
 wschod:S(`<path d="M14 44a18 18 0 0 1 36 0M6 44h52M32 8v12M24 14l8-6 8 6M16 30l-4-3M48 30l4-3"/>`),
 zachod:S(`<path d="M14 44a18 18 0 0 1 36 0M6 44h52M32 8v12M24 14l8 6 8-6M16 30l-4-3M48 30l4-3"/>`),
 uwaga:S(`<path d="M32 8L4 56h56z"/><path d="M32 26v14M32 47v1"/>`),
 ok:S(`<circle cx="32" cy="32" r="24"/><path d="M20 33l8 8 16-17"/>`),
 termo:S(`<path d="M26 40V12a6 6 0 0 1 12 0v28a11 11 0 1 1-12 0z"/><path d="M32 22v24"/>`),
 mapa:S(`<path d="M6 14l16-6 20 8 16-6v40l-16 6-20-8-16 6z"/><path d="M22 8v40M42 16v40"/>`),
 glos:S(`<path d="M10 26h10l14-12v36L20 38H10z"/><path d="M42 24a10 10 0 0 1 0 16M48 18a18 18 0 0 1 0 28"/>`),
 stop:S(`<rect x="16" y="16" width="32" height="32" rx="3"/>`),
 odsw:S(`<path d="M50 30A18 18 0 1 0 44 46"/><path d="M50 14v16H34"/>`),
 ust:S(`<path d="M10 20h44M10 32h44M10 44h44"/><circle cx="22" cy="20" r="5" fill="#03050c"/><circle cx="42" cy="32" r="5" fill="#03050c"/><circle cx="28" cy="44" r="5" fill="#03050c"/>`),
 pin:S(`<path d="M32 58S12 38 12 24a20 20 0 0 1 40 0c0 14-20 34-20 34z"/><circle cx="32" cy="24" r="7"/>`),
 x:S(`<path d="M16 16l32 32M48 16L16 48"/>`),
 graj:S(`<path d="M20 12l30 20-30 20z"/>`), pauza:S(`<path d="M22 12v40M42 12v40"/>`),
 mroz:S(`<path d="M32 6v52M8 19l48 26M8 45l48-26M26 10l6 5 6-5M26 54l6-5 6 5"/>`),
 upal:S(SLONCE(32,32,13))
};
const ik=(n,kl)=>`<i class="neon ${kl||"ik"}">${IK[n]||""}</i>`;

/* ---- kody pogody WMO → opis, ikona, kolor ---- */
const KOD={0:["Bezchmurnie","slonce","ksiezyc"],1:["Przeważnie pogodnie","malo","maloN"],2:["Częściowo pochmurno","malo","maloN"],3:["Pochmurno","chmura","chmura"],45:["Mgła","mgla"],48:["Mgła, szadź","mgla"],
 51:["Słaba mżawka","mzawka"],53:["Mżawka","mzawka"],55:["Gęsta mżawka","deszcz"],56:["Marznąca mżawka","lod"],57:["Marznąca mżawka","lod"],
 61:["Słaby deszcz","deszcz"],63:["Deszcz","deszcz"],65:["Ulewny deszcz","ulewa"],66:["Marznący deszcz","lod"],67:["Marznący deszcz","lod"],
 71:["Słaby śnieg","snieg"],73:["Śnieg","snieg"],75:["Duży śnieg","snieg"],77:["Ziarna śniegu","snieg"],80:["Przelotny deszcz","deszcz"],81:["Przelotne opady","deszcz"],82:["Ulewy","ulewa"],
 85:["Przelotny śnieg","snieg"],86:["Duży śnieg","snieg"],95:["Burza","burza"],96:["Burza z gradem","burza"],99:["Silna burza z gradem","burza"]};
const KOLOR={slonce:"#ffc04a",ksiezyc:"#b8c6ff",malo:"#ffc04a",maloN:"#b8c6ff",chmura:"#9fd8ff",mgla:"#c9d2e3",mzawka:"#5aa0ff",deszcz:"#5aa0ff",ulewa:"#4f7dff",snieg:"#e8f4ff",lod:"#7fe6ff",burza:"#c77dff"};
const kod=(k,dzien)=>{ const x=KOD[k]||["–","chmura"]; const i=dzien===0&&x[2]?x[2]:x[1]; return {o:x[0],i,c:KOLOR[i]||"#3fd0ff"}; };
const KIER=["północny","północno-wschodni","wschodni","południowo-wschodni","południowy","południowo-zachodni","zachodni","północno-zachodni"];
const kier=d=>d==null?"":KIER[Math.round(((d%360)+360)%360/45)%8];
const silaW=v=>v<12?"słaby":v<29?"umiarkowany":v<50?"silny":"bardzo silny";
const DNI=["niedziela","poniedziałek","wtorek","środa","czwartek","piątek","sobota"];
const DNIk=["Nd","Pn","Wt","Śr","Cz","Pt","Sb"];
const MIES=["stycznia","lutego","marca","kwietnia","maja","czerwca","lipca","sierpnia","września","października","listopada","grudnia"];
const hh=s=>s?s.slice(11,16):"–";
const st=x=>x==null||isNaN(x)?"–":Math.round(x)+"°";
const godzT=t=>new Date(t).toLocaleTimeString("pl-PL",{hour:"2-digit",minute:"2-digit"});
const slSt=x=>{ const v=Math.round(x); const a=Math.abs(v); const s=(v<0?"minus ":"")+a; return s+" "+(a===1?"stopień":(a%10>=2&&a%10<=4&&(a%100<10||a%100>=20))?"stopnie":"stopni"); };

/* ================= DANE ================= */
/* audyt 29.12: dane z serwisu pogodowego trafiają na ekran – same liczby i zwykły tekst, żadnych znaczników */
function bezTagow(o,gl){ gl=gl||0; if(typeof o==="string") return o.replace(/[<>&"'`]/g,"").slice(0,200); if(!o||typeof o!=="object"||gl>6) return o;
  if(Array.isArray(o)){ for(let i=0;i<o.length;i++) if(typeof o[i]!=="number") o[i]=bezTagow(o[i],gl+1); return o; }
  for(const k of Object.keys(o)) o[k]=bezTagow(o[k],gl+1); return o; }
const hostRV=h=>/^https:\/\/[\w.-]+\.rainviewer\.com$/.test(String(h||""))?h:"https://tilecache.rainviewer.com";
async function jfetch(u,ms){ const ac=new AbortController(), to=setTimeout(()=>ac.abort(),ms||15000);
  try{ const r=await fetch(u,{signal:ac.signal,cache:"no-store",referrerPolicy:"no-referrer",credentials:"omit"}); if(!r.ok) throw new Error("HTTP "+r.status); const j=await r.json(); return /^https:\/\/api\.open-meteo\.com\//.test(u)?bezTagow(j):j; } finally{ clearTimeout(to); } }
function urlProg(p){ return "https://api.open-meteo.com/v1/forecast?latitude="+r4(p.lat)+"&longitude="+r4(p.lon)
  +"&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,precipitation,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index"
  +"&hourly=temperature_2m,apparent_temperature,precipitation_probability,precipitation,snowfall,weather_code,cloud_cover,visibility,wind_speed_10m,wind_gusts_10m,dew_point_2m,is_day,relative_humidity_2m,pressure_msl,uv_index"
  +"&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,snowfall_sum,precipitation_probability_max,wind_speed_10m_max,wind_gusts_10m_max,sunrise,sunset,uv_index_max"
  +"&timezone=Europe%2FWarsaw&forecast_days=8&wind_speed_unit=kmh"; }
function cacheGet(){ try{ return bezTagow(JSON.parse(localStorage.getItem(KCACHE)||"null")); }catch(e){ return null; } }
function cacheSet(o){ try{ localStorage.setItem(KCACHE,JSON.stringify(o)); }catch(e){} }
const kluczP=p=>r4(p.lat)+","+r4(p.lon);
let DANE=null, BLAD="", laduje=false;
async function wczytaj(wymus){
  const p=C.wyb, c=cacheGet();
  if(c&&c.k===kluczP(p)){ DANE=c; if(!wymus&&Date.now()-c.t<5*60e3){ BLAD=""; return DANE; } }
  else DANE=null;
  if(navigator.onLine===false){ BLAD="offline"; return DANE; }
  laduje=true; renderStatus();
  try{ const d=await jfetch(urlProg(p)); DANE={k:kluczP(p),t:Date.now(),d}; cacheSet(DANE); BLAD=""; }
  catch(e){ BLAD=navigator.onLine===false?"offline":"blad"; }
  finally{ laduje=false; }
  return DANE; }

/* ---- ważne dla seniora – najbliższe 24 h ---- */
/* {id, c:kolor, i:ikona, t:tytuł, r:rada, k:kiedy, pop:okienko+powiadomienie} */
function uwagi(h,dl,od){
  const W=[]; const n=Math.min(h.time.length,od+24);
  const zakres=f=>{ let a=-1,b=-1; for(let i=od;i<n;i++) if(f(i)){ if(a<0) a=i; b=i; } return a<0?null:[h.time[a],h.time[b]]; };
  const kiedy=z=>{ const d=x=>new Date(x).toDateString()===new Date().toDateString()?"Dziś":"Jutro"; return d(z[0])+" "+hh(z[0])+(z[0]===z[1]?"":" – "+(d(z[0])===d(z[1])?"":d(z[1]).toLowerCase()+" ")+hh(z[1])); };
  const T=h.temperature_2m, AT=h.apparent_temperature, P=h.precipitation, K=h.weather_code, G=h.wind_gusts_10m, VI=h.visibility, DP=h.dew_point_2m, SN=h.snowfall, PP=h.precipitation_probability||[];
  const LOD=[56,57,66,67]; let z;
  const dodaj=(id,c,i,t,r,zz,pop)=>W.push({id,c,i,t,r,k:zz?kiedy(zz):"",pop});
  if(z=zakres(i=>LOD.includes(K[i]))) dodaj("golo","#ff3b3b","uwaga","Gołoledź – bardzo ślisko","Lepiej nie wychodzić z domu.",z,1);
  else if(z=zakres(i=>T[i]<=1&&(P[i]>0.05||(T[i]-DP[i]<1.5&&T[i]>-8)))) dodaj("slisko","#ff3b3b","uwaga","Ślisko na chodnikach","Uważaj przy wyjściu, buty z dobrą podeszwą.",z,1);
  if(z=zakres(i=>[95,96,99].includes(K[i]))) dodaj("burza","#ff3b3b","burza","Burza","Zostań w domu, gdy grzmi.",z,1);
  if(z=zakres(i=>G[i]>=60)) dodaj("wiatr","#ff3b3b","wiatr","Bardzo silny wiatr","Uważaj na gałęzie, lepiej zostać w domu.",z,1);
  else if(z=zakres(i=>G[i]>=45)) dodaj("wiatr2","#ffc04a","wiatr","Silny wiatr","Uważaj na spacerze.",z,0);
  if(z=zakres(i=>SN[i]>=0.3||[71,73,75,77,85,86].includes(K[i]))) dodaj("snieg","#ff3b3b","snieg","Pada śnieg","Ślisko – ostrożnie na chodnikach.",z,1);
  if(z=zakres(i=>AT[i]<=-10)) dodaj("mroz","#ff3b3b","mroz","Silny mróz","Ciepło się ubierz: czapka i rękawiczki.",z,1);
  if(z=zakres(i=>T[i]>=30)) dodaj("upal","#ff3b3b","upal","Upał","Pij dużo wody, unikaj słońca w południe.",z,1);
  if(z=zakres(i=>(VI&&VI[i]!=null&&VI[i]<1000)||[45,48].includes(K[i]))) dodaj("mgla","#ffc04a","mgla","Mgła","Słabo widać – ostrożnie przy przechodzeniu przez ulicę.",z,0);
  if(!W.some(w=>["burza","snieg"].includes(w.id))&&(z=zakres(i=>(PP[i]||0)>=60&&i<od+12))) dodaj("parasol","#5aa0ff","parasol","Weź parasol","Deszcz jest prawdopodobny.",z,0);
  const uvm=dl.uv_index_max?dl.uv_index_max[0]:0;
  if(uvm>=8) dodaj("uv","#ff3b3b","slonce","Bardzo mocne słońce (UV "+Math.round(uvm)+")","Unikaj słońca w południe, kapelusz i krem z filtrem.",null,1);
  else if(uvm>=6) dodaj("uv6","#ffc04a","slonce","Mocne słońce (UV "+Math.round(uvm)+")","Kapelusz i krem z filtrem w południe.",null,0);
  return W; }

/* ---- UV ---- */
const uvOpis=u=>u<3?"niskie":u<6?"umiarkowane":u<8?"wysokie":u<11?"bardzo wysokie":"ekstremalne";
const uvKolor=u=>u<3?"#7dffb0":u<6?"#ffe14a":u<8?"#ffa53d":u<11?"#ff4a4a":"#c77dff";
const uvProc=u=>Math.max(0,Math.min(100,Math.round(u/11*100)));

/* ================= WIDOK ================= */
function renderStatus(){ const s=$("status");
  if(laduje&&!DANE){ s.innerHTML=`<div class="stat">Pobieram pogodę dla: <b>${ESC(C.wyb.n)}</b>…</div>`; return; }
  if(BLAD){ const kiedy=DANE?new Date(DANE.t).toLocaleString("pl-PL",{day:"numeric",month:"long",hour:"2-digit",minute:"2-digit"}):"";
    s.innerHTML=`<div class="stat zle"><span>${BLAD==="offline"?"Brak internetu.":"Serwis pogodowy nie odpowiada."} ${DANE?`Pokazuję pogodę zapisaną <b>${kiedy}</b>.`:"Pogoda pokaże się po połączeniu z internetem."}</span><button type="button" class="duzy maly" id="ponow" style="--c1:#ffc04a">Spróbuj ponownie</button></div>`;
    $("ponow").onclick=()=>odswiez(true); return; }
  s.innerHTML=""; }
/* kafel, który po dotknięciu pokazuje szczegóły tuż pod sobą */
function kafel(c,et,wart,op,ikona,kl,szcz,extra){ return `<button type="button" class="kafel klik ${kl||""}" style="--c1:${c}" data-sz="${szcz||""}" aria-expanded="false">${ikona?ik(ikona,"tlo"):""}<small class="et">${et}</small><div><div class="wart">${wart}</div>${op?`<div class="op">${op}</div>`:""}${extra||""}</div><span class="wiecej">więcej ⌄</span></button>`; }
function idxTeraz(h,c){ let od=0; const t=(c.time||"").slice(0,13); for(let i=0;i<h.time.length;i++){ if(h.time[i].slice(0,13)>=t){ od=i; break; } } return od; }
function pasekUV(u){ return `<div class="uvPas"><i style="width:${uvProc(u)}%;background:${uvKolor(u)}"></i></div>`; }
function render(){
  renderStatus(); $("miejsceN").textContent=C.wyb.n;
  const T=$("teraz");
  if(!DANE){ T.innerHTML=`<div class="trOp">${laduje?"Pobieranie…":"Brak danych"}</div>`; ["uwagi","siatka","pory","godziny","dni"].forEach(i=>$(i).innerHTML=""); return; }
  const d=DANE.d, c=d.current||{}, h=d.hourly, dl=d.daily, k=kod(c.weather_code,c.is_day), od=idxTeraz(h,c);
  const otw=OTW;   // który kafel był rozwinięty – po odświeżeniu otwieramy go znowu
  T.style.setProperty("--c1",k.c); T.dataset.sz="teraz";
  T.innerHTML=`<div class="trGora">${ik(k.i,"trIk")}<div><div class="trTemp">${st(c.temperature_2m)}</div><div class="trOp">${ESC(k.o)}</div></div></div>
   <div class="trDol"><span>Odczuwalna <b>${st(c.apparent_temperature)}</b></span><span>Dziś <b>${st(dl.temperature_2m_min[0])}</b> do <b>${st(dl.temperature_2m_max[0])}</b></span></div>
   <div class="akt"><span class="live"><i></i>NA ŻYWO</span><span id="aktT"></span></div><span class="wiecej">więcej ⌄</span>`;
  aktT();
  const W=uwagi(h,dl,od);
  $("uwagi").innerHTML=W.length?W.map(w=>`<div class="kafel uwaga${w.pop?" alarm":""}" style="--c1:${w.c}">${ik(w.i)}<div><b>${ESC(w.t)}</b><span>${ESC(w.r)}</span>${w.k?`<span>${ESC(w.k)}</span>`:""}</div></div>`).join("")
    :`<div class="kafel uwaga" style="--c1:#7dffb0">${ik("ok")}<div><b>Spokojna pogoda</b><span>Bez ślizgawicy, burz i silnego wiatru w ciągu doby.</span></div></div>`;
  const pmax=Math.max(0,...(h.precipitation_probability||[]).slice(od,od+12).filter(x=>x!=null));
  const ciS=Math.round(c.pressure_msl||0), uv=c.uv_index!=null?c.uv_index:(h.uv_index?h.uv_index[od]:0), uvm=dl.uv_index_max?dl.uv_index_max[0]:uv;
  $("siatka").innerHTML=
    kafel(uvKolor(uv),"Słońce UV",`${uvProc(uv)}<small class="jd">%</small>`,`UV ${(Math.round(uv*10)/10).toString().replace(".",",")} – ${uvOpis(uv)}<br>dziś najwyżej ${uvProc(uvm)}%`,"slonce","","uv",pasekUV(uv))+
    kafel("#9fd8ff","Wiatr",`${Math.round(c.wind_speed_10m||0)} <small class="jd">km/h</small>`,`${silaW(c.wind_speed_10m||0)}, ${kier(c.wind_direction_10m)}`,"wiatr","","wiatr")+
    kafel("#5aa0ff","Deszcz",`${pmax}%`,`szansa w ciągu 12 godzin${c.precipitation>0?`, teraz ${c.precipitation.toFixed(1).replace(".",",")} mm`:""}`,"parasol","","deszcz")+
    kafel("#3fd0ff","Wilgotność",`${Math.round(c.relative_humidity_2m||0)}%`,c.relative_humidity_2m>=85?"wilgotno":c.relative_humidity_2m<=35?"sucho":"w normie","kropla","","wilg")+
    kafel("#b8c6ff","Ciśnienie",`${ciS} <small class="jd">hPa</small>`,ciS<1000?"niskie":ciS>1025?"wysokie":"w normie","cisn","","cisn")+
    kafel("#ffc04a","Słońce",`${hh(dl.sunrise[0])}<small class="jd"> wschód</small><br>${hh(dl.sunset[0])}<small class="jd"> zachód</small>`,"dzień trwa "+dlugDnia(dl,0),"wschod","","sw");
  /* pory dnia: dziś i jutro – rano, w dzień, wieczorem, w nocy */
  const PORY=[["Rano",8],["W dzień",13],["Wieczorem",19],["W nocy",23]], dzis=h.time[od].slice(0,10), teraz=new Date(c.time||Date.now()).getHours();
  let ps=[]; for(let dzien=0;dzien<2&&ps.length<4;dzien++){ for(const [n,g] of PORY){ if(dzien===0&&g<=teraz) continue; if(ps.length>=4) break;
      const dat=new Date(dzis+"T12:00"); dat.setDate(dat.getDate()+dzien); const ds=isoD(dat);
      const i=h.time.indexOf(ds+"T"+String(g).padStart(2,"0")+":00"); if(i<0) continue; const kk=kod(h.weather_code[i],h.is_day?h.is_day[i]:1), p=h.precipitation_probability?.[i]||0;
      ps.push(kafel(kk.c,(dzien?"Jutro ":"Dziś ")+n.toLowerCase(),st(h.temperature_2m[i]),ESC(kk.o)+(p>=30?(/deszcz|mżawk|opad|ulew|burza|śnieg/i.test(kk.o)?` (${p}%)`:`, deszcz ${p}%`):""),"","pora","g"+i,"").replace('<small class="et">',ik(kk.i,"ik poraIk")+'<small class="et">')); } }
  $("pory").innerHTML=ps.join("");
  let gs=""; const n=Math.min(h.time.length,od+24);
  for(let i=od;i<n;i++){ const t=h.time[i], kk=kod(h.weather_code[i],h.is_day?h.is_day[i]:1), p=h.precipitation_probability?.[i]??0, nd=t.slice(11,13)==="00"&&i>od;
    gs+=`<button type="button" class="kafel godz klik${nd?" nd":""}" style="--c1:${kk.c}" data-sz="h${i}" aria-expanded="false"><small>${i===od?"teraz":nd?"jutro 0:00":String(+t.slice(11,13))+":00"}</small>${ik(kk.i)}<b>${st(h.temperature_2m[i])}</b><span class="pr">${p>=20?p+"% deszcz":""}</span></button>`; }
  $("godziny").innerHTML=gs;
  let ds=""; for(let i=0;i<Math.min(7,dl.time.length);i++){ const t=dl.time[i], kk=kod(dl.weather_code[i],1), dz=new Date(t+"T12:00");
    ds+=`<button type="button" class="kafel dzien klik" style="--c1:${kk.c}" data-sz="d${i}" aria-expanded="false"><div class="dn"><b>${i===0?"Dziś":i===1?"Jutro":DNIk[dz.getDay()]}</b><small>${dz.getDate()} ${MIES[dz.getMonth()].slice(0,3)}</small></div>${ik(kk.i)}`
     +`<div class="do"><b>${ESC(kk.o)}</b><small>deszcz ${dl.precipitation_probability_max?.[i]??"–"}%${dl.snowfall_sum[i]>0?`, śnieg ${dl.snowfall_sum[i].toFixed(1).replace(".",",")} cm`:""}${dl.wind_gusts_10m_max[i]>=45?`, silny wiatr`:""}</small></div>`
     +`<div class="dt"><b>${st(dl.temperature_2m_max[i])}</b><small>${st(dl.temperature_2m_min[i])}</small></div></button>`; }
  $("dni").innerHTML=ds;
  OTW=null; if(otw){ const el=document.querySelector(`[data-sz="${otw}"]`); if(el) rozwin(el,true); }
  alarmy(W);
}
const isoD=d=>d.getFullYear()+"-"+String(d.getMonth()+1).padStart(2,"0")+"-"+String(d.getDate()).padStart(2,"0");
function dlugDnia(dl,i){ i=i||0; if(!dl.sunrise||!dl.sunrise[i]) return ""; const m=(new Date(dl.sunset[i])-new Date(dl.sunrise[i]))/60000; return Math.floor(m/60)+" h "+Math.round(m%60)+" min"; }
async function odswiez(wymus){ await wczytaj(wymus); render(); if(wymus&&!BLAD) dymek("Pogoda odświeżona"); }

/* ================= SZCZEGÓŁY POD KAFLEM ================= */
let OTW=null;
const godzN=t=>String(+t.slice(11,13))+":00";
function wiersze(rows){ return `<div class="szW">`+rows.filter(Boolean).map(r=>`<div><span>${r[0]}</span><b>${r[1]}</b></div>`).join("")+`</div>`; }
/* lista godzin z paskiem – łatwa do przeczytania */
function slupki(tyt,od,ile,wart,max,opis,kolor){ const h=DANE.d.hourly; let s=`<h3>${tyt}</h3><div class="szL">`;
  for(let i=od;i<Math.min(h.time.length,od+ile);i++){ const v=wart(i); if(v==null) continue; const pr=Math.max(2,Math.min(100,v/max*100));
    s+=`<div class="szR"><span class="szG">${i===idxTeraz(h,DANE.d.current)?"teraz":godzN(h.time[i])}</span><span class="szP"><i style="width:${pr}%;background:${typeof kolor==="function"?kolor(v):kolor}"></i></span><b>${opis(v,i)}</b></div>`; }
  return s+`</div>`; }
function szczegoly(kl){
  const d=DANE.d, c=d.current, h=d.hourly, dl=d.daily, od=idxTeraz(h,c), fx=x=>(Math.round(x*10)/10).toString().replace(".",",");
  if(kl==="teraz"){ const vis=h.visibility?.[od];
    return wiersze([["Temperatura",st(c.temperature_2m)],["Odczuwalna",st(c.apparent_temperature)],["Opad teraz",fx(c.precipitation||0)+" mm"],["Zachmurzenie",Math.round(c.cloud_cover||0)+"%"],
      ["Widoczność",vis==null?"–":vis>=10000?"ponad 10 km":fx(vis/1000)+" km"],["Wiatr",Math.round(c.wind_speed_10m||0)+" km/h, porywy "+Math.round(c.wind_gusts_10m||0)],["Wilgotność",Math.round(c.relative_humidity_2m||0)+"%"],["Ciśnienie",Math.round(c.pressure_msl||0)+" hPa"]])
     +slupki("Temperatura w najbliższych godzinach",od,12,i=>h.temperature_2m[i]+20,55,(v,i)=>st(h.temperature_2m[i]),"#3fd0ff"); }
  if(kl==="uv"){ const uv=c.uv_index??0;
    return `<p class="szInfo">Indeks UV mówi, jak mocno praży słońce. 0–2 niskie, 3–5 umiarkowane, 6–7 wysokie, 8–10 bardzo wysokie, 11 i więcej ekstremalne. 100% to poziom ekstremalny (UV 11).</p>`
     +wiersze([["Teraz",`UV ${fx(uv)} (${uvProc(uv)}%) – ${uvOpis(uv)}`],["Dziś najwyżej",`UV ${fx(dl.uv_index_max?.[0]??0)} (${uvProc(dl.uv_index_max?.[0]??0)}%)`],["Jutro najwyżej",`UV ${fx(dl.uv_index_max?.[1]??0)} (${uvProc(dl.uv_index_max?.[1]??0)}%)`],
       ["Rada",(dl.uv_index_max?.[0]??0)>=6?"kapelusz, okulary, krem z filtrem":(dl.uv_index_max?.[0]??0)>=3?"w południe przyda się czapka":"nie trzeba się chronić"]])
     +slupki("Siła słońca dziś",od,14,i=>h.uv_index?.[i],11,v=>`${uvProc(v)}%`,uvKolor); }
  if(kl==="wiatr") return wiersze([["Teraz",Math.round(c.wind_speed_10m||0)+" km/h – "+silaW(c.wind_speed_10m||0)],["Porywy",Math.round(c.wind_gusts_10m||0)+" km/h"],["Wieje z kierunku",kier(c.wind_direction_10m)]])
     +slupki("Porywy wiatru",od,12,i=>h.wind_gusts_10m[i],80,v=>Math.round(v)+" km/h",v=>v>=60?"#ff4a4a":v>=45?"#ffc04a":"#9fd8ff");
  if(kl==="deszcz") return wiersze([["Suma dziś",fx(dl.precipitation_sum[0]||0)+" mm"],["Jutro",(dl.precipitation_probability_max?.[1]??0)+"%, "+fx(dl.precipitation_sum[1]||0)+" mm"]])
     +slupki("Szansa deszczu",od,12,i=>h.precipitation_probability?.[i]??0,100,(v,i)=>v+"%"+(h.precipitation[i]>=0.1?`, ${fx(h.precipitation[i])} mm`:""),"#5aa0ff");
  if(kl==="wilg") return `<p class="szInfo">Wilgotne powietrze (ponad 85%) wydaje się zimniejsze zimą i duszne latem.</p>`
     +slupki("Wilgotność",od,12,i=>h.relative_humidity_2m?.[i],100,v=>Math.round(v)+"%","#3fd0ff");
  if(kl==="cisn"){ const p=h.pressure_msl||[], za3=p[od+3], za12=p[od+12], zm=za12!=null?za12-c.pressure_msl:0;
    return wiersze([["Teraz",Math.round(c.pressure_msl)+" hPa"],["Za 3 godziny",za3!=null?Math.round(za3)+" hPa":"–"],["Za 12 godzin",za12!=null?Math.round(za12)+" hPa":"–"],
      ["Zmiana",Math.abs(zm)<2?"stałe":zm>0?"rośnie (pogoda się poprawia)":"spada (możliwa zmiana pogody)"]])
     +`<p class="szInfo">Norma to około 1013 hPa. Szybki spadek ciśnienia bywa odczuwalny jako ból głowy lub senność.</p>`; }
  if(kl==="sw"){ const z=dl.sunrise[1]?((new Date(dl.sunset[1])-new Date(dl.sunrise[1]))-(new Date(dl.sunset[0])-new Date(dl.sunrise[0])))/60000:0;
    return wiersze([["Wschód dziś",hh(dl.sunrise[0])],["Zachód dziś",hh(dl.sunset[0])],["Dzień trwa",dlugDnia(dl,0)],["Jutro wschód",hh(dl.sunrise[1])],["Jutro zachód",hh(dl.sunset[1])],
      ["Jutro dzień",(z>=0?"dłuższy o ":"krótszy o ")+Math.abs(Math.round(z))+" min"]]); }
  if(kl[0]==="g"||kl[0]==="h"){ const i=+kl.slice(1), kk=kod(h.weather_code[i],h.is_day?.[i]??1);
    return `<h3>${new Date(h.time[i]).toDateString()===new Date().toDateString()?"Dziś":"Jutro"} o ${godzN(h.time[i])} – ${ESC(kk.o)}</h3>`
     +wiersze([["Temperatura",st(h.temperature_2m[i])],["Odczuwalna",st(h.apparent_temperature[i])],["Szansa deszczu",(h.precipitation_probability?.[i]??0)+"%"],["Opad",fx(h.precipitation[i]||0)+" mm"],
       h.snowfall[i]>0?["Śnieg",fx(h.snowfall[i])+" cm"]:null,["Wiatr",Math.round(h.wind_speed_10m[i])+" km/h, porywy "+Math.round(h.wind_gusts_10m[i])],["Słońce UV",h.uv_index?uvProc(h.uv_index[i])+"%":"–"]]); }
  if(kl[0]==="d"){ const j=+kl.slice(1), t=dl.time[j], dz=new Date(t+"T12:00"); let r="";
    [6,9,12,15,18,21].forEach(g=>{ const i=h.time.indexOf(t+"T"+String(g).padStart(2,"0")+":00"); if(i<0) return; const kk=kod(h.weather_code[i],h.is_day?.[i]??1);
      r+=`<div class="szDz" style="--c1:${kk.c}"><span>${g}:00</span>${ik(kk.i)}<b>${st(h.temperature_2m[i])}</b><small>${ESC(kk.o)}${(h.precipitation_probability?.[i]||0)>=20?`, deszcz ${h.precipitation_probability[i]}%`:""}</small></div>`; });
    return `<h3>${DNI[dz.getDay()]}, ${dz.getDate()} ${MIES[dz.getMonth()]}</h3>`
     +wiersze([["Najcieplej",st(dl.temperature_2m_max[j])],["Najzimniej",st(dl.temperature_2m_min[j])],["Deszcz",(dl.precipitation_probability_max?.[j]??0)+"%, "+fx(dl.precipitation_sum[j]||0)+" mm"],
       dl.snowfall_sum[j]>0?["Śnieg",fx(dl.snowfall_sum[j])+" cm"]:null,["Wiatr w porywach",Math.round(dl.wind_gusts_10m_max[j])+" km/h"],["Słońce UV",uvProc(dl.uv_index_max?.[j]??0)+"% – "+uvOpis(dl.uv_index_max?.[j]??0)],["Wschód / zachód",hh(dl.sunrise[j])+" / "+hh(dl.sunset[j])]])
     +(r?`<h3>W ciągu dnia</h3><div class="szDni">${r}</div>`:""); }
  return ""; }
function zwin(){ document.querySelectorAll(".szcz").forEach(e=>e.remove()); document.querySelectorAll('[aria-expanded="true"]').forEach(e=>{ e.setAttribute("aria-expanded","false"); const w=e.querySelector(".wiecej"); if(w) w.textContent="więcej ⌄"; }); OTW=null; }
function rozwin(el,bezPrzewijania){
  const kl=el.dataset.sz; if(!kl||!DANE) return;
  const byl=OTW===kl; zwin(); if(byl) return;
  const p=document.createElement("div"); p.className="szcz"; p.style.setProperty("--c1",getComputedStyle(el).getPropertyValue("--c1")||"#3fd0ff");
  p.innerHTML=szczegoly(kl)+`<button type="button" class="duzy maly zw" style="--c1:#9fb0d6">Zwiń</button>`;
  p.querySelector(".zw").onclick=()=>{ zwin(); el.scrollIntoView({block:"nearest",behavior:"smooth"}); };
  /* godziny w poziomym pasku: szczegóły pod całym paskiem */
  const kont=el.closest("#godziny"); if(kont) kont.after(p); else el.after(p);
  el.setAttribute("aria-expanded","true"); const w=el.querySelector(".wiecej"); if(w) w.textContent="zwiń ⌃"; OTW=kl;
  if(!bezPrzewijania) setTimeout(()=>{ const r=p.getBoundingClientRect(); if(r.bottom>innerHeight) p.scrollIntoView({block:"nearest",behavior:"smooth"}); },40); }
document.addEventListener("click",e=>{ const k=e.target.closest(".klik,#teraz"); if(k&&!e.target.closest(".szcz")) rozwin(k); });

/* ================= NA ŻYWO ================= */
function aktT(){ const s=$("aktT"); if(!s||!DANE) return; const m=Math.round((Date.now()-DANE.t)/60000);
  s.textContent=m<1?"sprawdzone przed chwilą":m===1?"sprawdzone minutę temu":m<5?`sprawdzone ${m} minuty temu`:m<60?`sprawdzone ${m} minut temu`:"sprawdzone o "+godzT(DANE.t); }

/* ================= OKIENKA Z OSTRZEŻENIEM ================= */
/* czerwone okienko pokazuje się raz na ostrzeżenie (i dzień); telefon dostaje też powiadomienie z apki działającej w tle */
function alarmy(W){
  const dz=isoD(new Date()); let wid={}; try{ wid=JSON.parse(localStorage.getItem("pogoda_alarmy")||"{}"); }catch(e){}
  Object.keys(wid).forEach(k=>{ if(wid[k]!==dz) delete wid[k]; });
  const nowe=W.filter(w=>w.pop&&!wid[w.id]);
  if(!nowe.length||!$("alarm").hidden) return;
  const w=nowe[0]; const o=$("alarm");
  o.innerHTML=`<div class="alarmK">${ik(w.i,"alarmIk")}<h2>${ESC(w.t)}</h2><p>${ESC(w.r)}</p>${w.k?`<p class="alarmKiedy">${ESC(w.k)}</p>`:""}
    <div class="alarmP"><button type="button" class="duzy" id="alarmCzytaj" style="--c1:#ffffff">${ik("glos")}Przeczytaj</button><button type="button" class="duzy alarmOk" id="alarmOk" style="--c1:#ff3b3b">Rozumiem</button></div></div>`;
  o.hidden=false; STOS.push("alarm"); try{ history.pushState({o:"alarm"},""); }catch(e){}
  try{ A&&A.wibruj&&A.wibruj(); }catch(e){}
  $("alarmOk").onclick=()=>{ wid[w.id]=dz; try{ localStorage.setItem("pogoda_alarmy",JSON.stringify(wid)); }catch(e){} zamknijOkno("alarm"); setTimeout(()=>alarmy(W),400); };
  $("alarmCzytaj").onclick=()=>{ const t="Uwaga! "+w.t+". "+w.r+" "+(w.k||""); if(A&&A.mow) A.mow(t); else if(window.speechSynthesis){ const u=new SpeechSynthesisUtterance(t); u.lang="pl-PL"; speechSynthesis.speak(u); } };
}

/* ---- zegar ---- */
function zegar(){ const d=new Date(); $("godz").textContent=d.toLocaleTimeString("pl-PL",{hour:"2-digit",minute:"2-digit"}); $("data").textContent=DNI[d.getDay()]+", "+d.getDate()+" "+MIES[d.getMonth()]; }

/* ================= CZYTANIE NA GŁOS ================= */
function tekstMowy(){ if(!DANE) return "Nie mam jeszcze pogody. Sprawdź internet.";
  const d=DANE.d, c=d.current, h=d.hourly, dl=d.daily, od=idxTeraz(h,c), k=kod(c.weather_code,c.is_day);
  let t=`${C.wyb.n}. Teraz ${slSt(c.temperature_2m)}, ${k.o.toLowerCase()}. Odczuwalna ${slSt(c.apparent_temperature)}. `;
  t+=`Dziś od ${slSt(dl.temperature_2m_min[0])} do ${slSt(dl.temperature_2m_max[0])}. `;
  const pmax=Math.max(0,...(h.precipitation_probability||[]).slice(od,od+12).filter(x=>x!=null));
  t+=pmax>=60?"Prawdopodobnie będzie padać, weź parasol. ":pmax>=30?`Szansa na deszcz ${pmax} procent. `:"Raczej bez deszczu. ";
  t+=`Wiatr ${silaW(c.wind_speed_10m||0)}. `;
  uwagi(h,dl,od).filter(w=>w.id!=="parasol").forEach(w=>{ t+="Uwaga: "+w.t+". "; });
  const uv=c.uv_index||0; if(uv>=3) t+=`Słońce mocne, indeks UV ${Math.round(uv)}. `;
  if(dl.time[1]) t+=`Jutro ${kod(dl.weather_code[1],1).o.toLowerCase()}, od ${slSt(dl.temperature_2m_min[1])} do ${slSt(dl.temperature_2m_max[1])}.`;
  return t; }
let MOWI=false;
function ustawCzytaj(){ $("czytaj").innerHTML=MOWI?ik("stop")+"Zatrzymaj czytanie":ik("glos")+"Przeczytaj pogodę na głos"; $("czytaj").classList.toggle("mowi",MOWI); }
window.koniecMowy=()=>{ MOWI=false; ustawCzytaj(); };
function czytaj(){
  if(MOWI){ if(A&&A.cisza) A.cisza(); else if(window.speechSynthesis) speechSynthesis.cancel(); koniecMowy(); return; }
  const t=tekstMowy();
  if(A&&A.mow){ const ok=A.mow(t); if(ok===false){ dymek("Telefon nie ma głosu po polsku – sprawdź Ustawienia → Zamiana tekstu na mowę."); return; } }
  else if(window.speechSynthesis){ const u=new SpeechSynthesisUtterance(t); u.lang="pl-PL"; u.rate=.9; u.onend=koniecMowy; speechSynthesis.cancel(); speechSynthesis.speak(u); }
  else { dymek("Czytanie niedostępne"); return; }
  MOWI=true; ustawCzytaj(); }

/* ================= OKNA ================= */
const STOS=[];
function otworzOkno(id){ $(id).hidden=false; STOS.push(id); try{ history.pushState({o:id},""); }catch(e){} }
function zamknijOkno(id,zHist){ const el=$(id); if(el.hidden) return; el.hidden=true; const i=STOS.lastIndexOf(id); if(i>=0) STOS.splice(i,1); if(id==="mapaOkno") graj(false); if(!zHist){ try{ history.back(); }catch(e){} } }
addEventListener("popstate",()=>{ const id=STOS[STOS.length-1]; if(id) zamknijOkno(id,true); });
window.wstecz=()=>{ const id=STOS[STOS.length-1]; if(id){ zamknijOkno(id); return true; } return false; };   // przycisk Wstecz w telefonie

/* ---- ustawienia ---- */
function lista(){ const L=[...C.moje.map(m=>[m.n,m.lat,m.lon]),...PRESETY.filter(p=>!C.moje.some(m=>m.n===p[0]))];
  $("lista").innerHTML=L.map((p,i)=>`<button type="button" data-l="${i}" aria-pressed="${kluczP({lat:p[1],lon:p[2]})===kluczP(C.wyb)}">${ESC(p[0])}</button>`).join("");
  $("lista").querySelectorAll("[data-l]").forEach(b=>b.onclick=()=>{ const p=L[+b.dataset.l]; ustaw({n:p[0],lat:p[1],lon:p[2]}); });
  $("litery").querySelectorAll("[data-r]").forEach(b=>b.setAttribute("aria-pressed",String(+b.dataset.r===C.r))); }
function ustaw(p){ C.wyb={n:p.n,lat:r4(p.lat),lon:r4(p.lon)};
  if(!PRESETY.some(x=>x[0]===p.n)&&!C.moje.some(m=>kluczP(m)===kluczP(C.wyb))){ C.moje.unshift(C.wyb); C.moje=C.moje.slice(0,6); }
  zapisz(); doTel(); lista(); SIATKA=null; render(); odswiez(false); zamknijOkno("ustOkno"); scrollTo({top:0}); dymek("Pogoda dla: "+p.n);
  if(MAPA){ MAPA.setView([C.wyb.lat,C.wyb.lon],7); znacznik(); } }
async function szukaj(){ const q=$("szukaj").value.trim(), w=$("wyniki"); if(q.length<2){ w.innerHTML=""; return; }
  if(/\d/.test(q)){ w.innerHTML=`<p>Wpisz samą nazwę miejscowości, bez ulicy i numeru.</p>`; return; }
  if(navigator.onLine===false){ w.innerHTML=`<p>Brak internetu – wybierz miejscowość z listy poniżej.</p>`; return; }
  w.innerHTML=`<p>Szukam…</p>`;
  try{ const d=await jfetch("https://geocoding-api.open-meteo.com/v1/search?count=8&language=pl&format=json&name="+encodeURIComponent(q.slice(0,60)),10000);
    const R=(d.results||[]).sort((a,b)=>(b.country_code==="PL")-(a.country_code==="PL"));
    if(!R.length){ w.innerHTML=`<p>Nic nie znaleziono. Sprawdź, czy nazwa jest dobrze wpisana.</p>`; return; }
    w.innerHTML=R.map((r,i)=>`<button type="button" data-i="${i}">${ESC(r.name)}<small>${ESC([r.admin2,r.admin1,r.country_code!=="PL"?r.country:""].filter(Boolean).join(", "))}</small></button>`).join("");
    w.querySelectorAll("[data-i]").forEach(b=>b.onclick=()=>{ const r=R[+b.dataset.i]; w.innerHTML=""; $("szukaj").value=""; ustaw({n:r.name,lat:r.latitude,lon:r.longitude}); });
  }catch(e){ w.innerHTML=`<p>Nie udało się wyszukać. Spróbuj za chwilę.</p>`; } }
function rozmiar(r){ C.r=r; zapisz(); document.documentElement.dataset.r=r; lista(); }

/* ================= MAPA ================= */
let MAPA=null, PIN=null, KLATKI=[], WARSTWY=[], IDX=0, GRA=false, TIMER=null, SIATKA=null, NAKL=null;
function mapaStart(){ if(MAPA){ setTimeout(()=>MAPA.invalidateSize(),60); warstwa(); return; }
  if(navigator.onLine===false){ $("mapaInfo").textContent="Mapa potrzebuje internetu."; return; }
  const L=window.L; if(!L){ $("mapaInfo").textContent="Mapa niedostępna."; return; }
  $("mapaInfo").remove();
  MAPA=L.map("mapa",{zoomControl:true,attributionControl:true,minZoom:4,maxZoom:11,keyboard:!document.documentElement.classList.contains("tv")}).setView([C.wyb.lat,C.wyb.lon],7);
  MAPA.attributionControl.setPrefix(false);
  MAPA.createPane("podklad"); MAPA.getPane("podklad").style.zIndex=150;
  L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png",{pane:"podklad",maxZoom:11,attribution:"© OpenStreetMap",className:"osm"}).addTo(MAPA);
  MAPA.createPane("pogoda"); MAPA.getPane("pogoda").style.zIndex=350;
  znacznik(); warstwa(); }
function znacznik(){ if(!MAPA) return; const L=window.L; if(PIN) PIN.remove();
  PIN=L.marker([C.wyb.lat,C.wyb.lon],{icon:L.divIcon({className:"pin",html:"<i></i>",iconSize:[26,26],iconAnchor:[13,13]}),keyboard:false}).addTo(MAPA); }
function czysc(){ graj(false); WARSTWY.forEach(w=>{ try{ MAPA.removeLayer(w); }catch(e){} }); WARSTWY=[]; KLATKI=[]; if(NAKL){ try{ MAPA.removeLayer(NAKL); }catch(e){} NAKL=null; } }
const leg=t=>$("leg").innerHTML=t;
async function warstwa(){
  $("warstwy").querySelectorAll("[data-w]").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.w===C.warstwa)));
  if(!MAPA) return; czysc(); const L=window.L, w=C.warstwa;
  $("czas").textContent="ładowanie…";
  if(navigator.onLine===false){ $("czas").textContent="brak internetu"; return; }
  try{
    if(w==="radar"){
      const d=await jfetch("https://api.rainviewer.com/public/weather-maps.json",12000); if(C.warstwa!==w) return;
      const fr=((d.radar&&d.radar.past)||[]).slice(-13); if(!fr.length) throw new Error("brak");
      fr.forEach(f=>{ const l=L.tileLayer(hostRV(d.host)+f.path+"/256/{z}/{x}/{y}/2/1_1.png",{pane:"pogoda",opacity:0,maxNativeZoom:7,maxZoom:11,tileSize:256,attribution:"Radar: RainViewer"}); l.addTo(MAPA); WARSTWY.push(l); KLATKI.push({t:f.time*1000,l}); });
      leg(`<span>słaby deszcz</span><span class="skala skR"></span><span>ulewa, grad</span>`);
      gotowe(KLATKI.length-1);
    } else if(w==="sat"){
      const krok=30*60e3, t0=Math.floor((Date.now()-40*60e3)/krok)*krok, T=[]; for(let i=4;i>=0;i--) T.push(t0-i*krok); T.push(Date.now());
      const nazwy=["mtg_fd:ir105_hrfi","msg_fes:ir108"]; let nr=C.satNr|0, bl=0;
      const zbuduj=()=>{ czysc(); T.forEach((t,i)=>{ const o={layers:nazwy[nr],format:"image/png",transparent:true,version:"1.3.0",pane:"pogoda",opacity:0,attribution:"Satelita: EUMETSAT",tileSize:512,maxZoom:11};
          if(i<T.length-1) o.time=new Date(t).toISOString().slice(0,19)+"Z";
          const l=L.tileLayer.wms("https://view.eumetsat.int/geoserver/wms",o); l.on("tileerror",()=>{ if(++bl===6&&nr===0){ nr=1; C.satNr=1; zapisz(); bl=0; zbuduj(); } }); l.addTo(MAPA); WARSTWY.push(l); KLATKI.push({t:i<T.length-1?t:Date.now(),l}); });
        gotowe(KLATKI.length-1,.75); };
      zbuduj();
      leg(`<span>bez chmur</span><span class="skala skS"></span><span>grube chmury</span>`);
    } else {
      $("czas").textContent="pobieranie prognozy…";
      const s=await siatka(); if(C.warstwa!==w) return;
      const pole=w==="chmury"?"cloud_cover":"precipitation";
      for(let i=s.od;i<Math.min(s.czasy.length,s.od+48);i++) KLATKI.push({t:new Date(s.czasy[i]).getTime(),i,pole,s});
      leg(w==="chmury"?`<span>pogodnie</span><span class="skala skC"></span><span>pochmurno</span>`:`<span>mały deszcz</span><span class="skala skP"></span><span>ulewa</span>`);
      gotowe(0);
    }
  }catch(e){ $("czas").textContent=navigator.onLine===false?"brak internetu":"nie udało się pobrać"; }
}
function gotowe(start,op){ $("suwak").max=Math.max(0,KLATKI.length-1); KLATKI.op=op||.7; klatka(start); }
function klatka(i){ if(!KLATKI.length) return; IDX=(i+KLATKI.length)%KLATKI.length; const k=KLATKI[IDX], op=KLATKI.op||.7;
  if(k.l) KLATKI.forEach((x,j)=>x.l&&x.l.setOpacity(j===IDX?op:0)); else rysujSiatke(k);
  $("suwak").value=IDX; const d=new Date(k.t), dz=d.toDateString()===new Date().toDateString();
  $("czas").textContent=(dz?"dziś ":DNIk[d.getDay()]+" ")+godzT(k.t); }
function graj(on){ GRA=!!on&&KLATKI.length>1; $("graj").innerHTML=GRA?IK.pauza:IK.graj; clearInterval(TIMER); if(GRA) TIMER=setInterval(()=>klatka(IDX+1),KLATKI[0]&&KLATKI[0].s?700:900); }
async function siatka(){ const p=C.wyb, kl="s"+kluczP(p);
  if(SIATKA&&SIATKA.k===kl&&Date.now()-SIATKA.t<45*60e3) return SIATKA;
  const N=9, dLat=2.4, dLon=4, la=[], lo=[];
  for(let a=0;a<N;a++) for(let b=0;b<N;b++){ la.push(r4(p.lat+dLat*(2*a/(N-1)-1))); lo.push(r4(p.lon+dLon*(2*b/(N-1)-1))); }
  const d=await jfetch("https://api.open-meteo.com/v1/forecast?latitude="+la.join(",")+"&longitude="+lo.join(",")+"&hourly=cloud_cover,precipitation&forecast_hours=50&timezone=Europe%2FWarsaw",20000);
  const Ar=Array.isArray(d)?d:[d]; if(Ar.length!==N*N) throw new Error("siatka");
  const czasy=Ar[0].hourly.time; let od=0; const now=new Date(); const tn=now.getFullYear()+"-"+String(now.getMonth()+1).padStart(2,"0")+"-"+String(now.getDate()).padStart(2,"0")+"T"+String(now.getHours()).padStart(2,"0");
  for(let i=0;i<czasy.length;i++) if(czasy[i].slice(0,13)>=tn){ od=i; break; }
  SIATKA={k:kl,t:Date.now(),N,czasy,od,A:Ar,b:[[p.lat-dLat,p.lon-dLon],[p.lat+dLat,p.lon+dLon]]}; return SIATKA; }
const CV=document.createElement("canvas");
function rysujSiatke(k){ const s=k.s, N=s.N, W=180, H=180; CV.width=W; CV.height=H; const g=CV.getContext("2d"), im=g.createImageData(W,H);
  const v=(a,b)=>{ const x=s.A[a*N+b].hourly[k.pole][k.i]; return x==null?0:x; };
  for(let y=0;y<H;y++){ const fa=(1-y/(H-1))*(N-1), a0=Math.min(N-2,Math.floor(fa)), ta=fa-a0;
    for(let x=0;x<W;x++){ const fb=x/(W-1)*(N-1), b0=Math.min(N-2,Math.floor(fb)), tb=fb-b0;
      const val=(v(a0,b0)*(1-tb)+v(a0,b0+1)*tb)*(1-ta)+(v(a0+1,b0)*(1-tb)+v(a0+1,b0+1)*tb)*ta, o=(y*W+x)*4;
      if(k.pole==="cloud_cover"){ const t=Math.max(0,Math.min(1,val/100)); im.data[o]=235; im.data[o+1]=240; im.data[o+2]=248; im.data[o+3]=Math.round(255*Math.pow(t,1.3)*.85); }
      else { const t=val<0.1?0:Math.min(1,Math.log(1+val*4)/Math.log(21)); const c=t<.5?[80+t*40,150+t*120,255]:[100+(t-.5)*310,210-(t-.5)*300,255-(t-.5)*400];
        im.data[o]=c[0]; im.data[o+1]=c[1]; im.data[o+2]=c[2]; im.data[o+3]=val<0.1?0:Math.round(120+135*t); } } }
  g.putImageData(im,0,0); const url=CV.toDataURL("image/png");
  if(!NAKL) NAKL=window.L.imageOverlay(url,s.b,{pane:"pogoda",opacity:.85,attribution:"Prognoza: Open-Meteo"}).addTo(MAPA); else NAKL.setUrl(url); }


/* ================= TELEFON: powiadomienia w tle i samoaktualizacja ================= */
function doTel(){ try{ A&&A.miejsce&&A.miejsce(C.wyb.n,C.wyb.lat,C.wyb.lon); }catch(e){} }
function stanA(){ try{ return A&&A.stan?JSON.parse(A.stan()):null; }catch(e){ return null; } }
function stanTel(){ const el=$("stanTel"), s=stanA(); if(!el) return;
  if(!s){ el.innerHTML=`<p>Dostępne w aplikacji na telefonie.</p>`; return; }
  el.innerHTML=`<p class="${s.powiad?"ok":"nie"}">${s.powiad?"✓ Ostrzeżenia pokazują się na telefonie, także gdy apka jest zamknięta.":"Powiadomienia z ostrzeżeniami są wyłączone."}</p>`
   +(s.powiad?"":`<button type="button" class="duzy maly" id="tPow" style="--c1:#ff5a5a">Włącz powiadomienia</button>`)
   +`<p class="${s.instaluj?"ok":"nie"}">${s.instaluj?"✓ Aktualizacje instalują się same.":"Automatyczne aktualizacje czekają na zgodę."}</p>`
   +(s.instaluj?"":`<button type="button" class="duzy maly" id="tIns" style="--c1:#ffc04a">Pozwól na aktualizacje</button>`)
   +`<p>Wersja ${ESC(s.wersja)}${s.info?" · "+ESC(s.info):""}</p><button type="button" class="duzy maly" id="tSpr" style="--c1:#7dffb0">Sprawdź aktualizację teraz</button>`
   +(A.recznie?`<button type="button" class="duzy maly" id="tRe" style="--c1:#9ab8ff">Pobierz najnowszą wersję ręcznie</button>`:"");
  const b=(id,f)=>{ const x=$(id); if(x) x.onclick=f; };
  b("tPow",()=>A.zgodaPowiadomien()); b("tIns",()=>A.zgodaInstalacji()); b("tSpr",()=>{ A.sprawdzAktualizacje(); dymek("Sprawdzam aktualizację…"); setTimeout(stanTel,4000); setTimeout(stanTel,20000); }); b("tRe",()=>A.recznie());
  startKarta(); }
/* jednorazowe ustawienie – widoczne tylko, dopóki ktoś (np. osoba instalująca) nie da zgód */
function startKarta(){ const s=stanA(), el=$("start"); if(!el) return;
  if(!s||(s.powiad&&s.instaluj)){ el.innerHTML=""; return; }
  el.innerHTML=`<div class="kafel uwaga" style="--c1:#ffc04a">${ik("ust")}<div><b>Jednorazowe ustawienie</b><span>Zezwól raz, a apka sama pokaże ostrzeżenia i sama się zaktualizuje.</span>
   ${s.powiad?"":`<button type="button" class="duzy maly" id="sPow" style="--c1:#ff5a5a">1. Włącz powiadomienia</button>`}
   ${s.instaluj?"":`<button type="button" class="duzy maly" id="sIns" style="--c1:#ffc04a">${s.powiad?"":"2. "}Pozwól na aktualizacje</button>`}</div></div>`;
  const b=(id,f)=>{ const x=$(id); if(x) x.onclick=f; };
  b("sPow",()=>A.zgodaPowiadomien()); b("sIns",()=>A.zgodaInstalacji()); }
window.poZgodzie=()=>{ startKarta(); stanTel(); };


/* ================= TELEWIZOR (Google TV) – sterowanie pilotem ================= */
const TV=(()=>{ try{ return !!(A&&A.tv&&A.tv()); }catch(e){ return false; } })()||/[?&]tv=1/.test(location.search);
if(TV){
  document.documentElement.classList.add("tv");
  if(C.ekran==null){ C.ekran=true; zapisz(); }   // telewizor = ekran pogody, nie gaśnie
  $("teraz").tabIndex=0;
  const SEL='button:not([disabled]),a[href],input,select,[tabindex="0"]';
  const widoczny=el=>{ if(el.closest("[hidden]")) return false; const r=el.getBoundingClientRect(); return r.width>0&&r.height>0; };
  const warstwa=()=>{ const id=STOS[STOS.length-1]; return id?$(id):document.body; };
  const kand=()=>[...warstwa().querySelectorAll(SEL)].filter(el=>widoczny(el)&&!(STOS.length===0&&el.closest(".okno")));
  function ruch(kier){
    const L=kand(); if(!L.length) return;
    const ak=document.activeElement; if(!ak||ak===document.body||!L.includes(ak)){ L[0].focus(); L[0].scrollIntoView({block:"center",behavior:"smooth"}); return; }
    const a=ak.getBoundingClientRect(), ax=a.left+a.width/2, ay=a.top+a.height/2; let best=null, bw=1e9;
    for(const el of L){ if(el===ak) continue; const r=el.getBoundingClientRect(), x=r.left+r.width/2, y=r.top+r.height/2, dx=x-ax, dy=y-ay;
      let glowny, boczny;
      if(kier==="ArrowDown"){ if(r.top<a.bottom-4&&dy<=4) continue; glowny=Math.max(0,r.top-a.bottom); boczny=Math.abs(dx); }
      else if(kier==="ArrowUp"){ if(r.bottom>a.top+4&&dy>=-4) continue; glowny=Math.max(0,a.top-r.bottom); boczny=Math.abs(dx); }
      else if(kier==="ArrowRight"){ if(r.left<a.right-4&&dx<=4) continue; glowny=Math.max(0,r.left-a.right); boczny=Math.abs(dy); }
      else { if(r.right>a.left+4&&dx>=-4) continue; glowny=Math.max(0,a.left-r.right); boczny=Math.abs(dy); }
      const w=glowny+boczny*2.5; if(w<bw){ bw=w; best=el; } }
    if(best){ best.focus({preventScroll:true}); best.scrollIntoView({block:"nearest",inline:"nearest",behavior:"smooth"});
      const r=best.getBoundingClientRect(); if(r.top<90||r.bottom>innerHeight-20) best.scrollIntoView({block:"center",behavior:"smooth"}); }
    else if(kier==="ArrowUp"&&STOS.length===0) scrollTo({top:0,behavior:"smooth"});
  }
  addEventListener("keydown",e=>{
    const k=e.key;
    if(!["ArrowUp","ArrowDown","ArrowLeft","ArrowRight"].includes(k)) return;
    const ak=document.activeElement;
    if(ak&&ak.tagName==="INPUT"&&(ak.type==="range"||ak.type==="search"||ak.type==="text")&&(k==="ArrowLeft"||k==="ArrowRight")) return;
    e.preventDefault(); ruch(k); },true);
  /* OK na pilocie na sekcji „teraz” */
  $("teraz").addEventListener("keydown",e=>{ if(e.key==="Enter"||e.key===" "){ e.preventDefault(); rozwin($("teraz")); } });
  /* po otwarciu okna (mapa, ustawienia, ostrzeżenie) pilot od razu w oknie */
  new MutationObserver(()=>{ const w=warstwa(); if(w!==document.body){ const L=kand(); const ok=w.querySelector("#alarmOk")||L[0]; if(ok&&!w.contains(document.activeElement)) setTimeout(()=>ok.focus(),50); } })
    .observe(document.body,{subtree:true,attributes:true,attributeFilter:["hidden"]});
  setTimeout(()=>{ if(document.activeElement===document.body) $("teraz").focus(); },600);
}

/* ================= START ================= */
document.documentElement.dataset.r=C.r;
$("miejsceIk").innerHTML=IK.pin;
$("mapaB").innerHTML=ik("mapa")+`<div><b>Mapa opadów</b><span>Gdzie teraz pada i co nadciąga</span></div>`;
$("odswiez").innerHTML=ik("odsw")+"Odśwież pogodę";
$("ustawB").innerHTML=ik("ust")+"Zmień miejscowość i litery";
$("mapaZamknij").innerHTML=IK.x; $("ustZamknij").innerHTML=IK.x; $("graj").innerHTML=IK.graj;
ustawCzytaj();
$("stopka").innerHTML=`Prognoza: Open-Meteo · oficjalne ostrzeżenia: <a href="https://meteo.imgw.pl/" target="_blank" rel="noopener">IMGW</a>`;
$("czytaj").onclick=czytaj;
$("odswiez").onclick=()=>odswiez(true);
const ustOtw=()=>{ lista(); stanTel(); $("nieGasnie").checked=!!C.ekran; otworzOkno("ustOkno"); };
$("ustawB").onclick=ustOtw; $("miejsce").onclick=ustOtw;
$("ustZamknij").onclick=()=>zamknijOkno("ustOkno");
$("mapaB").onclick=()=>{ otworzOkno("mapaOkno"); setTimeout(mapaStart,60); };
$("mapaZamknij").onclick=()=>zamknijOkno("mapaOkno");
$("warstwy").querySelectorAll("[data-w]").forEach(b=>b.onclick=()=>{ C.warstwa=b.dataset.w; zapisz(); warstwa(); });
$("graj").onclick=()=>graj(!GRA);
$("suwak").oninput=e=>{ graj(false); klatka(+e.target.value); };
$("szukajB").onclick=szukaj; $("szukaj").onkeydown=e=>{ if(e.key==="Enter"){ e.preventDefault(); szukaj(); } };
$("litery").querySelectorAll("[data-r]").forEach(b=>b.onclick=()=>rozmiar(+b.dataset.r));
const ekran=()=>{ try{ A&&A.ekran&&A.ekran(!!C.ekran); }catch(e){} };
$("nieGasnie").onchange=e=>{ C.ekran=e.target.checked; zapisz(); ekran(); };
ekran();
zegar(); setInterval(zegar,15000);
const c0=cacheGet(); if(c0&&c0.k===kluczP(C.wyb)) DANE=c0;
doTel(); startKarta(); render(); odswiez(false);
setInterval(()=>{ if(document.visibilityState==="visible") odswiez(false); },5*60e3);
setInterval(aktT,30e3);
document.addEventListener("visibilitychange",()=>{ if(document.visibilityState==="visible"){ zegar(); startKarta(); odswiez(false); } });
addEventListener("online",()=>odswiez(true));
addEventListener("offline",()=>{ BLAD="offline"; renderStatus(); });
})();
