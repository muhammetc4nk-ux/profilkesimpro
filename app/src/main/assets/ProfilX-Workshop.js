'use strict';

const Workshop = (() => {
 const systems = {
  balcony: [
   {id:'CB40',title:'AKPA · CB40',url:'https://akpaas.com.tr/wp-content/uploads/2024/07/CB40-Cam-Balkon-Sistemi.pdf',
    fixedPanels:3,profiles:['11721','3045','10282','6798','6799']},
   {id:'AB40',title:'Asistal · AB40',url:'https://asistal.com/storage/products/media/3688/ab40-m-2025-v2.pdf'},
   {id:'AB40T',title:'Asistal · AB40T',url:'https://asistal.com/storage/products/media/235/asistal-ab40t-montaj-katalogu.pdf'},
   {id:'RFG46',title:'ASAŞ / Rescara · RFG46+',url:'https://www.yavuzaluminyum.com/docs/rescara/rfg-46%2B-yavuz-metal.pdf',stock:6000,fixedPanels:3}
  ],
  pvc: [
   {id:'ZENDOW70',title:'Egepen · Zendow 70 (L36 / Z58)',url:'https://www.marmarapen.com/wp-content/uploads/2019/03/urun-katalogu.pdf',
    face:36,codes:['12600','12625','12615'],sashPay:[50,34,18],recordPay:[72,56,40],fixedGlass:[82,66,50],sashGlass:[182,166,150]},
   {id:'INOVA',title:'REHAU · INOVA Sürme',url:'https://pendor.com.tr/wp-content/uploads/2026/02/REHAU-INOVA_SURME.pdf',
    manual:true,sliding:true,profiles:['334508','334509','334511','334512','334513','334514','334515','334516',
      '334517','334518','334542','334543','334544','334545','334546','334547','334548','334549']}
  ],
  thermal: [
   {id:'TM55',title:'Asistal · TM55',url:'https://asistal.com/storage/products/media/4398/tm55-2026-v1.pdf',
    manual:true,profiles:['TM55 01','TM55 03','TM55 22','TM55 21','TM55 25','TM55 11','TM55 12','TM55 14']},
   {id:'EWT55',title:'Saray · EWT 55',url:'https://saray.com/drive/ALU%20%7C%20CATALOG%20-%20ALU%20%7C%20KATALOG/1.%20Door%20-%20Window%20Systems%20%7C%20Kap%C4%B1%20-%20Pencere%20Sistemleri/EWT%2055.pdf',
    manual:true,profiles:['55-9009-9017','55-9009-B-9017-B','55-9001-9002','55-9003-9004','55-9020-9021','55-9022-9023']},
   {id:'RWT55',title:'ASAŞ / Rescara · RWT 55',url:'https://www.rescara.com.tr/Sites/1/upload/files/06_RWT55_KATALOG-418.pdf',manual:true,profiles:['AT55F01','AT55M01','AT55V04']},
   {id:'RWT64',title:'ASAŞ / Rescara · RWT 64',url:'https://www.rescara.com.tr/sites/1/upload/files/ASAS_Mimari_Sistemler_RWT64-317.pdf',manual:true,profiles:['AT64F01','AT64M01','AT64V04']},
   {id:'RST116',title:'ASAŞ / Rescara · RST 116',url:'https://drive.temaaluminyum.com.tr/06%20-%20ASA%C5%9E%20CEPHE%20S%C4%B0STEMLER%C4%B0%20%28ASA%C5%9E%20FACEDE%20SYSTEMS%29/05%20-%20RST116%20S%C3%9CRME%20S%C4%B0STEM%C4%B0.pdf',manual:true,profiles:['AT116F16','AT116M03','AT116V01']}
  ]
 };
 systems.aldox=[];systems.c60=[];
 if(typeof ProfilXDesktopCatalog!=='undefined')Object.assign(systems,ProfilXDesktopCatalog.joinery);
 const supportsAutomatic=(type,item)=>['balcony','pvc'].includes(type)&&!item.manual;
 const findSystem=(type,state)=>systems[type]?.find(item=>item.id===state.brand)||
  (state.brand==='custom'&&state.customSeries?{id:'custom',title:state.customSeries,manual:true}:null);
 const labels = {aldox:'Aldox imalat',c60:'C60 imalat',pvc:'PVC Doğrama',balcony:'Cam Balkon',thermal:'Isı Yalıtımlı Doğrama'};
 const NS = 'http://www.w3.org/2000/svg';
 const fmt = new Intl.NumberFormat('tr-TR',{maximumFractionDigits:2});
 const number = x => fmt.format(x);
 const size = x => number(x)+' mm';
 const round = x => Math.round(x*100)/100;
 const $ = id => document.getElementById(id);
 const named = (parent,tag,value) => {
  const node = document.createElement(tag);
  if(value !== undefined) node.textContent = value;
  parent.append(node);
  return node;
 };
 function createFrame(module) {
  return {w:module==='balcony'?1800:1200,h:module==='balcony'?1900:1500,c:module==='balcony'?3:1,r:1,turn:0,head:0,sill:0,left:true,open:[],manual:[]};
 }
 function initial(module) {
  return {brand:'',stock:6000,kerf:3,frames:[createFrame(module)],selected:0,title:''};
 }
 function dimensions(frame,module,system) {
  const c=Number(frame.c),r=module==='balcony'?1:Number(frame.r);
  const w=Number(frame.w),h=Number(frame.h),turn=Number(frame.turn);
  const head=Number(frame.head??0),sill=Number(frame.sill??0);
  if(![head,sill].every(angle=>Number.isFinite(angle)&&Math.abs(angle)<=75))throw Error('Üst ve alt çizgi eğimi −75° ile 75° arasında olmalı.');
  const headRise=w*Math.tan(head*Math.PI/180),sillRise=w*Math.tan(sill*Math.PI/180);
  const rightH=h+sillRise-headRise;
  if(rightH<1||rightH>100000)throw Error('Eğimler nedeniyle sağ kasa boyu geçersiz.');
  if(![w,h].every(x=>Number.isFinite(x)&&x>=1&&x<=100000)
   || !Number.isInteger(c)||!Number.isInteger(r)||c<(module==='balcony'?2:1)||c>(module==='balcony'?24:12)||r<1||r>12
   || !Number.isFinite(turn)||Math.abs(turn)>179.9) throw Error('Kasa eni, boyu, bölme adedi veya dönüş açısı geçersiz.');
  const x=Array.from({length:c+1},(_,i)=>i*w/c),y=Array.from({length:r+1},(_,i)=>i*h/r);
  if(system?.face) {
   const face=system.face;
   for(let i=1;i<c;i++) x[i]=face+i*(w-2*face)/c;
   for(let i=1;i<r;i++) y[i]=face+i*(h-2*face)/r;
  }
  if(module!=='balcony') {
   for(const [coordinates,source] of [[x,frame.columns],[y,frame.rows]]) {
    if(!Array.isArray(source)||source.length!==coordinates.length-2) continue;
    source.forEach((value,index)=>{coordinates[index+1]=Number(value);});
    if(coordinates.some((value,index)=>!Number.isFinite(value)||(index>0&&value<=coordinates[index-1]))) {
     throw Error('Kayıt eksenleri artan sırada ve kasa sınırları içinde olmalı.');
    }
   }
  }
  const panels=[];
  for(let row=0;row<r;row++) for(let col=0;col<c;col++) {
   const id=row*c+col+1;
   panels.push({id,x:x[col],y:y[row],w:x[col+1]-x[col],h:y[row+1]-y[row],row,col,
    opening:module==='balcony'||frame.open.includes(id)});
  }
  return {c,r,w,h,turn,head,sill,headRise,sillRise,rightH,x,y,panels};
 }
 function calculate(frame,module,system,d) {
  const {w,h,c,r,panels}=d;
  const result={pieces:[],glasses:[],sashes:[],notes:[]};
  const positive=(value,label)=>{
   if(!Number.isFinite(value)||round(value)<=0) throw Error(label+' için ölçü yetersiz.');
   return round(value);
  };
  function cut(code,label,l,qty=1,material='profile') {
   if(!qty)return;
   result.pieces.push({code,label,l:positive(l,label),qty,material});
  }
  function glass(id,w,h) { result.glasses.push({id,w:positive(w,'Cam eni'),h:positive(h,'Cam boyu')}); }
  function sash(id,w,h,label) { result.sashes.push({id,w:positive(w,'Kanat eni'),h:h==null?null:positive(h,'Kanat boyu'),label}); }
  if(!system)return result;
  if(d.head||d.sill) {
   result.notes.push('Eğimli kasa için katalogdan doğrulanmış kesimleri elle girin. Düz kasa payları bu çizime uygulanmaz.');
   manualCuts();
   return result;
  }
  if(system.manual) {
   result.notes.push('Katalog föyünden girilen kesimler kullanılır. Yerleşim ölçüleri cam sipariş ölçüsü değildir.');
   manualCuts();
   return result;
  }
  if(module==='balcony') {
   const {id}=system;
   if(system.fixedPanels&&c!==system.fixedPanels)
    throw Error('Bu imalat föyü üç kanatlı düz cephe içindir.');
   let gw,gh;
   if(id==='AB40') {
    gw=(w-28-(c-1)*5.5)/c;gh=h-185;
    if(gw>650||h-135>2200)throw Error('AB40 ölçü sınırı: en 650 mm, kanat boyu 2.200 mm.');
    cut('AB40-11','Yatay kasa',w,2);cut('AB40-31','Yan kasa',h-124.6,2);
    cut('AB40-21','Uç kanat yatayı',gw-29,4);cut('AB40-21','Ara kanat yatayı',gw-14,(c-2)*2);
    cut('CCh-8S','Cam contası',gh-17,c,'seal');
    panels.forEach(({id})=>sash(id,gw-(id===1||id===c?29:14),h-135,'Kanat yatay profil boyu'));
    result.notes.push('Yan kasa −124,6 mm. Kanat boyu −135 mm. Cam boyu kanattan 50 mm kısa.');
   } else if(id==='AB40T') {
    const sw=(w-125.2-(c-2)*23.8)/c,sh=h-129.6;
    gw=sw-3;gh=sh-70;
    cut('AB40T-01','Yatay kasa',w,2);cut('AB40T-12','Yan kasa',h-118.6,2);
    cut('AB40T-12','Yan kanat',sh,c*2);cut('AB40T-14','Kanat kilitleme',sh);
    cut('AB40T-11','Yatay kanat',sw,c*2);cut('AB40-EP2','Yatay fitil',sw+19,c*4,'seal');
    cut('AB40-EP1','Yan fitil',sh,(c+1)*2,'seal');
    panels.forEach(({id})=>sash(id,sw,sh,'Kanat yatay profil boyu'));
    result.notes.push('Yan kasa −118,6 mm. Kanat boyu −129,6 mm. Cam kanattan ende 3 mm, boyda 70 mm kısa.');
   } else if(id==='CB40') {
    gw=(w-40-(c-1)*5)/c;gh=h-180;
    cut('11721','Yatay kasa',w,2);cut('3045','Yan kasa',h-120,2);
    cut('10282','Yatay kanat',gw-10,6);
    cut('6798','Cam H profili',gh-23);cut('6799','Cam H profili',gh-23);
    panels.forEach(({id})=>sash(id,gw-10,null,'Kanat yatay profil boyu'));
    result.notes.push('AKPA CB40 imalat föyü · Üç eşit cam. Yan kasa −120 mm, cam boyu −180 mm, yatay kanat cam eninden 10 mm kısa.');
   } else if(id==='RFG46') {
    gw=(w-54.4-(c-1)*4.3)/c;gh=h-167.8;
    cut('RFG46 F 01','Yatay kasa',w,2);cut('RFG46 F 05','Yan kasa',h-27.2,2);
    cut('RFG46 V 06','Uç kanat yatayı',gw-20.2,4);cut('RFG46 V 06','Ara kanat yatayı',gw-8.6,2);
    for(const [code,count] of [['A 09',4],['A 11',1],['A 10',1]])cut('RFG46 '+code,'Dikey profil',h-206,count);
    panels.forEach(({id})=>sash(id,gw-(id===2?8.6:20.2),null,'Kanat yatay profil boyu'));
    result.notes.push('Yan kasa −27,2 mm. Cam boyu −167,8 mm. Katalog, kanat boyu için ayrı dikey profil kesimlerini gösterir (dış boy −206 mm).');
   }
   panels.forEach(({id})=>glass(id,gw,gh));
  } else if(module==='pvc') {
   const [frameCode,recordCode,sashCode]=system.codes;
   const deductions=(values,part)=>[values[Number(part.col>0)+Number(part.col+1<c)],values[Number(part.row>0)+Number(part.row+1<r)]];
   cut(frameCode,'Üst ve alt kasa',w+6,2);cut(frameCode,'Sağ ve sol kasa',h+6,2);
   cut(recordCode,'Dikey orta kayıt',h-system.recordPay[0],c-1);
   for(let col=0;col<c;col++) {
    const pay=system.recordPay[Number(col>0)+Number(col+1<c)];
    cut(recordCode,'Yatay orta kayıt · '+(col+1)+'. sütun',d.x[col+1]-d.x[col]-pay,r-1);
   }
   for(const p of panels) {
    if(p.opening) {
     const [px,py]=deductions(system.sashPay,p);
     sash(p.id,p.w-px,p.h-py,'Kanat kesim ölçüsü');
     cut(sashCode,'Kanat yatayı · B'+p.id,p.w-px,2);
     cut(sashCode,'Kanat dikeyi · B'+p.id,p.h-py,2);
    }
    const [gx,gy]=deductions(p.opening?system.sashGlass:system.fixedGlass,p);
    glass(p.id,p.w-gx,p.h-gy);
   }
   result.notes.push('Zendow TD 2017.12, föy 2.1–2.2. 12600 L36 kasa, 12625 T40 orta kayıt ve 12615 Z58 kanat.');
   result.notes.push('Kasa +6 mm. Kanat −50/34/18 mm. Orta kayıt −72/56/40 mm.');
  } else {
   result.notes.push('Katalog kesim föyünden girilen kesimler kullanılır. Yerleşim ölçüleri cam sipariş ölçüsü değildir.');
   manualCuts();
  }
  return result;

  function manualCuts() {
   for(const item of frame.manual) {
    if(!item.label&&!item.l) continue;
    if(!String(item.code).trim()||!Number.isInteger(item.qty)||item.qty<1||item.qty>999)
     throw Error('Kesim satırında katalog profilini ve 1–999 arası adet girin.');
    if((system.profiles||system.codes)&&!(system.profiles||system.codes).includes(item.code))throw Error('Katalogdaki profil kodunu seçin.');
    cut(item.code.trim(),item.label||'Kesim',Number(item.l),item.qty);
    const angles=[item.left,item.right].filter(a=>a!==''&&a!=null);
    if(angles.some(a=>!Number.isFinite(a)||Math.abs(a)>90))throw Error('Kesim açıları en fazla 90° olabilir.');
    result.pieces[result.pieces.length-1].angles=[item.left,item.right];
   }
  }
 }
 function pack(cuts,stock,kerf) {
  if(!Number.isFinite(stock)||stock<.01||!Number.isFinite(kerf)||kerf<0) throw Error('Stok boyu ve testere payını kontrol edin.');
  const profiles=new Map();
  for(const cut of cuts) {
   if(cut.material==='seal')continue;
   if(!profiles.has(cut.code))profiles.set(cut.code,[]);
   const pieces=profiles.get(cut.code);
   for(let i=0;i<cut.qty;i++)pieces.push(cut);
  }
  const capacity=Math.round(stock*100);
  const packed=[];
  for(const [code,pieces] of profiles) {
   const sizes=pieces.sort((a,b)=>b.l-a.l).map(piece=>({piece,need:Math.round(piece.l*100)+Math.round(kerf*100)}));
   const tooLong=sizes.filter(entry=>entry.need>capacity).map(entry=>entry.piece);
   const fit=sizes.filter(entry=>entry.need<=capacity);
   const empty=()=>({left:capacity,pieces:[]});
   let bars=[];
   for(const {piece,need} of fit) {
    let bar=null;
    for(const item of bars)if(item.left>=need&&(!bar||item.left<bar.left))bar=item;
    if(!bar){bar=empty();bars.push(bar);}
    bar.left-=need;bar.pieces.push(piece);
   }
   const lower=Math.ceil(fit.reduce((sum,item)=>sum+item.need,0)/capacity);
   let budget=45000, optimal=lower===bars.length;
   if(fit.length<=60)for(let count=lower;count<bars.length&&budget>0;count++) {
    const candidate=Array.from({length:count},empty);
    if(place(0,candidate)){bars=candidate;optimal=true;break;}
    if(budget>0&&count+1===bars.length)optimal=true;
   }
   function place(i,trial) {
    if(i===fit.length)return true;
    if(--budget<0)return false;
    const {piece,need}=fit[i],seen=new Set();
    for(const bar of trial) {
     if(bar.left<need||seen.has(bar.left))continue;
     seen.add(bar.left);bar.left-=need;bar.pieces.push(piece);
     if(place(i+1,trial))return true;
     bar.pieces.pop();bar.left+=need;
     if(budget<=0)break;
    }
    return false;
   }
   packed.push({code,bars,tooLong,optimal});
  }
  return packed;
 }
 function graph(parent,width,height,description) {
  const node=document.createElementNS(NS,'svg');
  node.setAttribute('viewBox','0 0 '+width+' '+height);
  node.setAttribute('role','img');node.setAttribute('aria-label',description);
  node.classList.add('tech-figure');parent.append(node);return node;
 }
 function svg(parent,tag,attributes,label) {
  const node=document.createElementNS(NS,tag);
  for(const [key,value] of Object.entries(attributes))node.setAttribute(key,value);
  if(label!==undefined)node.textContent=label;
  parent.append(node);return node;
 }
 function explicitHandle(frame,id){
  const value=frame.panelHandles?.[id];
  return Object.hasOwn(ProfilXMontage.handleLabels,value)?value:'auto';
 }
 function drawFrame(parent,d,module,frame,compact=false) {
  const g=graph(parent,660,380,'Ölçülendirilmiş kasa ön görünüşü');
  const sliding=findSystem(module,current)?.sliding;
  const low=Math.min(0,d.headRise),high=Math.max(d.h,d.h+d.sillRise);
  const scale=Math.min(485/d.w,234/(high-low)),w=d.w*scale;
  const x=(660-w)/2,y=(305-(high-low)*scale)/2-low*scale;
  const project=(px,py)=>{
   const fraction=px/d.w;
   return [x+px*scale,y+(fraction*d.headRise+py*(d.h+fraction*(d.sillRise-d.headRise))/d.h)*scale];
  };
  const polygon=(coords,style)=>svg(g,'polygon',{points:coords.map(([px,py])=>project(px,py).join(',')).join(' '),...style});
  polygon([[0,0],[d.w,0],[d.w,d.h],[0,d.h]],{fill:'#d5e6ed',stroke:current.color||'#183c53','stroke-width':5});
  const marks=svg(g,'g',{class:'figure-dimensions'});
  for(const p of d.panels) {
   const pad=Math.min(3/scale,p.w/5,p.h/5);
   const x1=p.x+pad,y1=p.y+pad,x2=p.x+p.w-pad,y2=p.y+p.h-pad;
   polygon([[x1,y1],[x2,y1],[x2,y2],[x1,y2]],
    {fill:p.opening?'#b1e7e1':'#dbeaf4',stroke:'#20546b','stroke-width':1,'data-panel':p.id});
   const center=project(p.x+p.w/2,p.y+p.h/2);
   const handle=explicitHandle(frame,p.id);
   if((handle==='left'||handle==='right')&&p.w*scale>16&&p.h*scale>25){
    const hx=handle==='left'?x1+Math.min(22,p.w*.18):x2-Math.min(22,p.w*.18);
    const [cx,cy]=project(hx,p.y+p.h*.52),grip=Math.min(13,p.h*scale*.17);
    svg(g,'line',{x1:cx,y1:cy-grip/2,x2:cx,y2:cy+grip/2,stroke:'#203644','stroke-width':3,'stroke-linecap':'round','pointer-events':'none'});
   }
   if(p.opening&&p.w*scale>20&&p.h*scale>20&&module!=='balcony'&&!sliding) {
    svg(g,'polyline',{points:[[x1,y1],[x2,p.y+p.h/2],[x1,y2]].map(([x,y])=>project(x,y).join(',')).join(' '),
      fill:'none',stroke:'#486e83','stroke-width':1,'stroke-dasharray':'4 3','pointer-events':'none'});
   }
   if(p.w*scale>18&&p.h*scale>15)svg(g,'text',{x:center[0],y:center[1]+4,'text-anchor':'middle','font-size':Math.min(13,p.w*scale/3.8),fill:'#12384b','pointer-events':'none'},
    (module==='balcony'?'K':'B')+p.id+(p.w*scale>34&&(module==='balcony'||sliding&&p.opening)?(module==='balcony'?({foldL:' ←',foldR:' →',fixed:' ·'}[frame.panelMotions?.[p.id]]||(frame.left?' ←':' →')):(frame.left?' ←':' →')):''));
  }
  g.append(marks);
  const below=y+high*scale+21;
  if(compact) {
   const top=y+low*scale-14;
   g.setAttribute('viewBox',[x-56,top,w+112,below+33-top].join(' '));
  }
  for (const panel of d.panels.filter(p=>p.row===d.r-1)) {
   const px=project(panel.x+panel.w/2,d.h)[0];
   if(panel.w*scale>47)svg(marks,'text',{x:px,y:below-4,'text-anchor':'middle',fill:'#345d70','font-size':11},number(round(panel.w)));
  }
  svg(marks,'path',{d:`M${x},${below-13}v13 h${w} v-13 M${x-8},${y}h-21 v${d.h*scale} h21`,fill:'none',stroke:'#173b56','stroke-width':1});
  svg(marks,'text',{x:330,y:below+21,'text-anchor':'middle',fill:'#133b55','font-size':15},size(d.w));
  svg(marks,'text',{x:x-39,y:y+d.h*scale/2,transform:`rotate(-90 ${x-39} ${y+d.h*scale/2})`,'text-anchor':'middle',fill:'#133b55','font-size':15},size(d.h));
  if(d.head||d.sill) {
   const right=x+w;
   const [,start]=project(d.w,0),[,end]=project(d.w,d.h);
   svg(marks,'path',{d:`M${right+8},${start}h21 V${end} h-21`,fill:'none',stroke:'#173b56','stroke-width':1});
   svg(marks,'text',{x:right+42,y:(start+end)/2,transform:`rotate(90 ${right+42} ${(start+end)/2})`,
    'text-anchor':'middle',fill:'#133b55','font-size':15},size(d.rightH));
  }
  return g;
 }
 function planPoints(frames) {
  let x=0,y=0,heading=0;
  return frames.map(({d},i)=>{
   if(i) heading+=d.turn*Math.PI/180;
   const segment={x,y,endX:x+d.w*Math.cos(heading),endY:y+d.w*Math.sin(heading)};
   x=segment.endX;y=segment.endY;return segment;
  });
 }
 function drawPlan(parent,frames,selected=-1) {
  const points=planPoints(frames);
  const xs=points.flatMap(p=>[p.x,p.endX]),ys=points.flatMap(p=>[p.y,p.endY]);
  const left=Math.min(...xs),top=Math.min(...ys),w=Math.max(...xs)-left,h=Math.max(...ys)-top;
  const scale=Math.min(530/Math.max(1,w),174/Math.max(1,h));
  const x=n=>(660-w*scale)/2+(n-left)*scale,y=n=>(252-h*scale)/2+(n-top)*scale;
  const graphEl=graph(parent,660,252,'Kasa planı ve dönüş açıları');
  for(const [i,p] of points.entries()) {
   const color=i===selected?'#008275':i%2?'#36767a':'#275a82';
   svg(graphEl,'line',{x1:x(p.x),y1:y(p.y),x2:x(p.endX),y2:y(p.endY),stroke:color,'stroke-width':i===selected?8:5,'stroke-linecap':'round','data-case':i});
   svg(graphEl,'circle',{cx:x(p.x),cy:y(p.y),r:4,fill:'#102b41'});
   if(i&&frames[i].d.turn)svg(graphEl,'text',{class:'figure-dimensions',x:x(p.x)+5,y:y(p.y)+20,'font-size':12,fill:'#133b55',
    stroke:'#f4f9fb','stroke-width':3,'paint-order':'stroke'},number(frames[i].d.turn)+'°');
   const px=(x(p.x)+x(p.endX))/2,py=(y(p.y)+y(p.endY))/2;
   svg(graphEl,'text',{x:px,y:py-10,'text-anchor':'middle','font-size':13,fill:'#122f42',stroke:'#f4f9fb','stroke-width':3,'paint-order':'stroke','pointer-events':'none'},'Kasa '+(i+1)+' · '+size(frames[i].d.w));
  }
  return graphEl;
 }
 function table(parent,headers) {
  const scroll=named(parent,'div');scroll.className='table-scroll';
  const node=named(scroll,'table');node.className='workshop-table';
  const header=node.createTHead().insertRow();
  headers.forEach(value=>named(header,'th',value).scope='col');
  const body=node.createTBody();
  return values=>{
   const row=body.insertRow();
   values.forEach(value=>named(row,'td',value));
  };
 }
 function action(parent,label,handler) {
  const button=named(parent,'button',label);
  button.type='button';button.onclick=handler;return button;
 }
 function field(parent,label,value,update,options={}) {
  const wrapper=named(parent,'label',label);
  const input=named(wrapper,'input');
  input.type=options.type||'number';input.value=value??'';
  if(input.type==='number') {
   input.step=options.step||'0.1';
   if(options.min!==undefined)input.min=options.min;
   if(options.max!==undefined)input.max=options.max;
  }
  input.onchange=()=>update(input.type==='number'&&input.value!==''?Number(input.value):input.value);
  return input;
 }
 let module='balcony', current=null, active=false;
 let clearProjectTools;
 let projection='elevation',geometry=[];
 const undo=[],redo=[],touches=new Map();
 let camera={zoom:1,x:0,y:0}, originalView=null, panMoved=false;
 function view(name,scroll=true) {
  for(const [id,pane,value] of [['workspaceDrawing','drawingPane','drawing'],['workspaceSettings','settingsPane','settings'],
   ['workspaceManufacturing','manufacturingPane','manufacturing']]){
   $(id).setAttribute('aria-pressed',String(name===value));$(pane).hidden=name!==value;
  }
  if(name!=='drawing')expand(false);
  if(scroll)window.scrollTo(0,0);
 }
 function expand(enabled) {
  document.body.classList.toggle('drawing-expanded',enabled);
  const button=$('expandDrawing');
  button.setAttribute('aria-pressed',String(enabled));
  button.textContent=enabled?'Tam ekrandan çık':'Tam ekran';
 }
 function selectCase(i) {
  if(i===current.selected)return;
  clearProjectTools();
  current.selected=i;persist();resetCamera();drawControls();render();
 }
 function resetCamera() {camera={zoom:1,x:0,y:0};}
 function drawStage() {
  const stage=$('drawingStage');stage.replaceChildren(); originalView=null;
  if(!geometry.length)return;
  const selected=geometry[current.selected];
  const view=projection==='plan'?drawPlan(stage,geometry,current.selected):drawFrame(stage,selected.d,module,selected.frame,true);
  originalView=view.getAttribute('viewBox').split(' ').map(Number);
  updateCamera();
 }
 function updateCamera() {
  const svg=$('drawingStage').firstElementChild;
  if(!svg||!originalView)return;
  const [x,y,w,h]=originalView;
  const width=w/camera.zoom,height=h/camera.zoom;
  svg.setAttribute('viewBox',[x+(w-width)/2+camera.x,y+(h-height)/2+camera.y,width,height].join(' '));
  $('zoomLevel').value=Math.round(camera.zoom*100)+'%';
 }
 function setZoom(target) {
  camera.zoom=Math.max(1,Math.min(target,8));
  if(camera.zoom===1)resetCamera();
  updateCamera();
 }
 function screenScale() {
  const stage=$('drawingStage');
  return camera.zoom*Math.min(stage.clientWidth/originalView[2],stage.clientHeight/originalView[3]);
 }
 function initStage() {
  const stage=$('drawingStage');
  $('workspaceDrawing').onclick=()=>view('drawing');
  $('workspaceSettings').onclick=()=>view('settings');
  $('drawingBrand').onclick=()=>{view('settings');$('projectFields').querySelector('select').focus();};
  $('workspaceManufacturing').onclick=()=>view('manufacturing');
  $('expandDrawing').onclick=()=>expand($('expandDrawing').getAttribute('aria-pressed')==='false');
  $('zoomIn').onclick=()=>setZoom(camera.zoom*1.25);
  $('zoomOut').onclick=()=>setZoom(camera.zoom/1.25);
  $('zoomFit').onclick=()=>{resetCamera();updateCamera();};
  for(const [id,name] of [['projectionElevation','elevation'],['projectionPlan','plan']])$(id).onclick=()=>{
   projection=name;resetCamera();
   $('projectionElevation').setAttribute('aria-pressed',String(name==='elevation'));
   $('projectionPlan').setAttribute('aria-pressed',String(name==='plan'));
   drawStage();
  };
  for(const [id,cls,invert] of [['drawingDimensions','hide-dimensions',true],['drawingGrid','stage-grid',false]]){
   stage.classList.toggle(cls,!invert);
   $(id).onclick=()=>{
    const on=$(id).getAttribute('aria-pressed')==='false';$(id).setAttribute('aria-pressed',String(on));
    stage.classList.toggle(cls,invert?!on:on);
   };
  }
  stage.addEventListener('wheel',event=>{
   if(!event.ctrlKey&&!event.metaKey)return;
   event.preventDefault();setZoom(camera.zoom*(event.deltaY<0?1.12:.89));
  },{passive:false});
  stage.onpointerdown=event=>{
   if(!originalView)return;
   if(!touches.size)panMoved=false;
   touches.set(event.pointerId,{x:event.clientX,y:event.clientY});
  };
  stage.onpointermove=event=>{
   if(!touches.has(event.pointerId))return;
   const previous=touches.get(event.pointerId),now={x:event.clientX,y:event.clientY};
   const dx=now.x-previous.x,dy=now.y-previous.y;
   const other=[...touches.entries()].find(([id])=>id!==event.pointerId)?.[1];
   if(other){
    const distance=Math.hypot(previous.x-other.x,previous.y-other.y);
    if(distance>10)setZoom(camera.zoom*Math.hypot(now.x-other.x,now.y-other.y)/distance);
    panMoved=true;
   }else if(camera.zoom>1&&(panMoved||Math.abs(dx)+Math.abs(dy)>3)){
    if(!panMoved)stage.setPointerCapture(event.pointerId);
    panMoved=true;const scale=screenScale();
    camera.x-=dx/scale;camera.y-=dy/scale;updateCamera();
   }
   touches.set(event.pointerId,now);
  };
  for(const event of ['pointerup','pointercancel','pointerleave'])stage.addEventListener(event,e=>touches.delete(e.pointerId));
  stage.onclick=event=>{
   if(panMoved)return;
   const part=event.target.closest('[data-case],[data-panel]');
   if(!part)return;
   if(part.dataset.case!==undefined){selectCase(Number(part.dataset.case));return;}
   if(module!=='balcony')togglePanel(current.frames[current.selected],Number(part.dataset.panel));
  };
  document.addEventListener('keydown',event=>{
   if(event.key==='Escape'&&document.body.classList.contains('drawing-expanded'))expand(false);
  });
 }
 function togglePanel(frame,id) {
  mutate(()=>{frame.open=frame.open.includes(id)?frame.open.filter(i=>i!==id):[...frame.open,id];});
 }
 function persist() {
  try{localStorage.setItem('profilx-workshop-'+module,JSON.stringify(current));}catch(error){}
 }
 function mutate(update,controls=true) {
  clearProjectTools();
  undo.push(JSON.stringify(current));if(undo.length>60)undo.shift();
  redo.length=0;update();persist();
  if(controls)drawControls();
  render();
 }
 function history(from,to) {
  if(!from.length)return;
  clearProjectTools();
  to.push(JSON.stringify(current));current=JSON.parse(from.pop());persist();drawControls();render();
 }
 function drawControls() {
  const state=current, frame=state.frames[state.selected],system=findSystem(module,state);
  const editor=$('caseFields'),project=$('projectFields'),quick=$('drawingQuickSettings');
  editor.replaceChildren();project.replaceChildren();quick.replaceChildren();
  named(quick,'h3',labels[module]+' · Kasa '+(state.selected+1));
  const quickFields=named(quick,'div');quickFields.className='grid';
  field(quickFields,'Dış en (mm)',frame.w,v=>mutate(()=>{frame.w=v;}),{min:1});
  field(quickFields,'Sol dış boy (mm)',frame.h,v=>mutate(()=>{frame.h=v;}),{min:1});
  const brandLabel=named(project,'label','Marka / seri');
  const select=named(brandLabel,'select');
  named(select,'option','Marka ve seri seçin').value='';
  const groups=new Map();
  for(const item of systems[module]) {
   if(state.automaticOnly&&!supportsAutomatic(module,item))continue;
   const [brand,title]=item.title.split(' · ');
   if(!groups.has(brand)){
    const group=named(select,'optgroup');group.label=brand;groups.set(brand,group);
   }
   named(groups.get(brand),'option',title||brand).value=item.id;
  }
  if(state.customSeries)named(select,'option',state.customSeries).value='custom';
  $('catalogMode').textContent=!system?'':system.manual
   ? 'Katalog kodları hazır. Katalogdaki kesim ölçülerini kasaya girerek stok planı oluşturabilirsin.'
   : 'Düz kasa kesimleri katalogdaki imalat paylarıyla hesaplanır.';
  $('drawingBrand').textContent=system?.title||'Marka seç';
  select.value=state.brand;
  select.onchange=()=>{
   if(state.frames.some(item=>item.manual?.length)&&
      !window.confirm('Marka değişince girilmiş profil kesimleri temizlenecek. Devam edilsin mi?')){
    select.value=state.brand;return;
   }
   mutate(()=>{
    state.brand=select.value;
    const chosen=findSystem(module,state);
    if(chosen?.stock)state.stock=chosen.stock;
    if(chosen?.fixedPanels)state.frames.forEach(f=>{f.c=chosen.fixedPanels;});
    state.frames.forEach(f=>{f.manual=[];});
   });
  };
  field(project,window.ProfilX?'Proje / klasör adı':'Proje adı',state.title,v=>mutate(()=>{state.title=v;},false),{type:'text'});
  field(project,'Stok boyu (mm)',state.stock,v=>mutate(()=>{state.stock=v;},false),{min:1});
  field(project,'Testere payı (mm / kesim)',state.kerf,v=>mutate(()=>{state.kerf=v;},false),{min:0});
  const color=field(project,'Profil rengi',state.color||'#3e4b53',v=>mutate(()=>{state.color=v;},false),{type:'color'});
  attachColorCode(color,'Özel profil rengi');
  $('drawingCatalog').disabled=!system?.url;
  for(const id of ['caseList','settingsCases']) {
   const list=$(id);list.replaceChildren();
   state.frames.forEach((frame,i)=>{
    const btn=action(list,'Kasa '+(i+1),()=>selectCase(i));
    btn.setAttribute('aria-pressed',String(i===state.selected));
   });
   const active=list.children[state.selected];
   if(active&&active.offsetLeft+active.offsetWidth>list.scrollLeft+list.clientWidth)
    list.scrollLeft=active.offsetLeft;
  }
  const update=(key,value,controls=false)=>mutate(()=>{frame[key]=value;},controls);
  $('caseHeading').textContent='Kasa '+(state.selected+1);
  $('caseRemove').disabled=state.frames.length<2;
  $('caseBefore').disabled=state.selected===0;
  $('caseAfter').disabled=state.selected===state.frames.length-1;
  field(editor,'Dış en (mm)',frame.w,v=>update('w',v,true),{min:1});
  field(editor,'Sol dış boy (mm)',frame.h,v=>update('h',v,true),{min:1});
  if(!state.automaticOnly){
   field(editor,'Üst çizgi eğimi (°)',frame.head??0,v=>update('head',v,true),{min:-75,max:75});
   field(editor,'Alt çizgi eğimi (°)',frame.sill??0,v=>update('sill',v,true),{min:-75,max:75});
  }
  const count=field(editor,module==='balcony'?'Kanat adedi':'Sütun adedi',frame.c,
   v=>mutate(()=>{frame.c=v;frame.columns=[];frame.open=[];frame.panelMotions={};frame.panelHandles={};}),{step:1,min:module==='balcony'?2:1,max:module==='balcony'?24:12});
  count.disabled=Boolean(system?.fixedPanels);
  if(module!=='balcony') field(editor,'Sıra adedi',frame.r,
   v=>mutate(()=>{frame.r=v;frame.rows=[];frame.open=[];frame.panelHandles={};}),{step:1,min:1,max:12});
  const turn=field(editor,'Önceki kasaya göre dönüş (°)',state.selected===0?0:frame.turn,v=>update('turn',v),{min:-179.9,max:179.9});
  turn.disabled=state.selected===0;
  if(module==='balcony'||system?.sliding) {
   const label=named(editor,'label',system?.sliding?'Kanat sürme yönü':'Kanat toplama yönü');
   const direction=named(label,'select');
   for(const value of ['Sol','Sağ'])named(direction,'option',value);
   direction.value=frame.left?'Sol':'Sağ';direction.onchange=()=>mutate(()=>{
    frame.left=direction.value==='Sol';frame.panelMotions={};
   });
   if(module==='balcony'){
    const details=named(editor,'details');
    named(details,'summary','Kanatların katlanma yönünü düzenle');
    for(let id=1;id<=Math.min(24,Number(frame.c)||0);id++){
     const choice=named(named(details,'label','Kanat '+id),'select');
     for(const [key,caption] of [['','Kasa yönünü kullan'],['foldL','Sola katlanır'],['foldR','Sağa katlanır'],['fixed','Sabit']])
      named(choice,'option',caption).value=key;
     choice.value=frame.panelMotions?.[id]||'';
     choice.onchange=()=>mutate(()=>{
      frame.panelMotions={...frame.panelMotions};
      if(choice.value)frame.panelMotions[id]=choice.value;else delete frame.panelMotions[id];
     },false);
    }
   }
  }
  try{
   const selectDetails=named(editor,'details');
   named(selectDetails,'summary','Kanatlarda kol seçimi');
   const items=named(selectDetails,'div');items.className='grid';
   for(const pane of dimensions(frame,module,system).panels){
    const label=named(items,'label',(module==='balcony'?'Kanat ':'Bölme ')+pane.id+' · Açma kolu');
    const choice=named(label,'select');
    for(const [key,caption] of Object.entries(ProfilXMontage.handleLabels))named(choice,'option',caption).value=key;
    choice.value=explicitHandle(frame,pane.id);
    choice.onchange=()=>mutate(()=>{
     (frame.panelHandles??={})[pane.id]=choice.value;
    },false);
   }
  }catch{}
  if(module!=='balcony') {
   try {
    const d=dimensions(frame,module,system);
    const custom=named(editor,'div');custom.className='case-divisions';
    named(custom,'strong','Kayıt eksenleri (mm)');
    const axis=named(custom,'div');axis.className='grid';
    for(const [axisLabel,points,key] of [['Soldan',d.x,'columns'],['Üstten',d.y,'rows']]) {
     points.slice(1,-1).forEach((value,i)=>{
      field(axis,axisLabel+' · '+(i+1),round(value),v=>mutate(()=>{
       const values=points.slice(1,-1);values[i]=v;frame[key]=values;
      }),{min:0.1});
     });
    }
    const buttons=named(custom,'div');buttons.className='actions';
    if(d.c>1||d.r>1)action(buttons,'Kayıtları eşitle',()=>mutate(()=>{frame.columns=[];frame.rows=[];}));
    for(const p of d.panels) {
     const cell=action(buttons,'B'+p.id+' · '+(p.opening?'Kanat':'Sabit'),()=>togglePanel(frame,p.id));
     cell.setAttribute('aria-pressed',String(p.opening));
    }
   }catch(error){}
  }
  if(system&&(system.manual||frame.head||frame.sill)) {
   const panel=named(editor,'div');panel.className='case-divisions';
   named(panel,'strong','Katalog föyünden kesim ekle');
   for(const [index,item] of frame.manual.entries()) {
    const row=named(panel,'div');row.className='grid manual-row';
    const available=system.profiles||system.codes;
    if(available) {
     const label=named(row,'label','Profil kodu');
     const picker=named(label,'select');
     for(const code of available)named(picker,'option',code);
     picker.value=item.code;picker.onchange=()=>mutate(()=>{item.code=picker.value;},false);
    } else field(row,'Katalog profil kodu',item.code,v=>mutate(()=>{item.code=v;},false),{type:'text'});
    field(row,'Parça adı',item.label,v=>mutate(()=>{item.label=v;},false),{type:'text'});
    field(row,'Kesim (mm)',item.l,v=>mutate(()=>{item.l=v;},false),{min:1});
    field(row,'Adet',item.qty,v=>mutate(()=>{item.qty=v;},false),{min:1,step:1});
    field(row,'Sol kesim açısı (°)',item.left,v=>mutate(()=>{item.left=v;},false),{min:-90,max:90});
    field(row,'Sağ kesim açısı (°)',item.right,v=>mutate(()=>{item.right=v;},false),{min:-90,max:90});
    action(row,'Sil',()=>mutate(()=>frame.manual.splice(index,1)));
   }
   action(panel,'Kesim satırı ekle',()=>mutate(()=>frame.manual.push({code:(system.profiles||system.codes)?.[0]??'',label:'',l:'',qty:1})));
  }
 }
 function render() {
  const wrap=$('workshopResult'),status=$('workshopStatus');
  const system=findSystem(module,current);
  wrap.replaceChildren();status.textContent='';status.hidden=true;
  $('drawingUndo').disabled=!undo.length;$('drawingRedo').disabled=!redo.length;
  let frames;
  try {frames=current.frames.map((frame,i)=>{
   try{return {frame,d:dimensions(frame,module,system),i};}
   catch(error){throw Error('Kasa '+(i+1)+' · '+error.message);}
  });}catch(error){status.textContent=error.message;status.hidden=false;geometry=[];drawStage();$('workshopPdf').disabled=true;return;}
  geometry=frames;drawStage();
  $('workshopPdf').disabled=false;
  const summary=named(wrap,'section');summary.className='sheet';
  named(summary,'h2',current.title||labels[module]+' · Teknik çizim');
  named(summary,'p',(system?.title||'Yerleşim çizimi')+' · '+frames.length+' kasa');
  if(frames.length>1)drawPlan(summary,frames);
  const addGeometry=table(summary,['Kasa','Dış en','Sol / sağ boy','Dönüş']);
  frames.forEach(({d,i})=>addGeometry(['Kasa '+(i+1),size(d.w),d.h===d.rightH?size(d.h):size(d.h)+' / '+size(d.rightH),i?number(d.turn)+'°':'Başlangıç']));
  const all=[];
  for(const {frame,d,i} of frames) {
   const card=named(wrap,'section');card.className='sheet workshop-frame';
   if(i!==current.selected)card.classList.add('frame-inactive');
   named(card,'h2','Kasa '+(i+1)+' · Ön görünüş');
   drawFrame(card,d,module,frame);
   if(d.head||d.sill) {
    const profileGeometry=table(card,['Kasa kenarı','Geometrik boy','Eğim']);
    profileGeometry(['Üst',size(Math.hypot(d.w,d.headRise)),number(d.head)+'°']);
    profileGeometry(['Alt',size(Math.hypot(d.w,d.sillRise)),number(d.sill)+'°']);
    const bays=table(card,['Bölme','Dış en','Sol boy','Sağ boy']);
    const displayHeight=(x,h)=>h*(d.h+(x/d.w)*(d.sillRise-d.headRise))/d.h;
    d.panels.forEach(p=>bays(['B'+p.id,size(p.w),size(displayHeight(p.x,p.h)),size(displayHeight(p.x+p.w,p.h))]));
   }
   const handles=d.panels.filter(panel=>explicitHandle(frame,panel.id)!=='auto');
   if(handles.length){
    const add=table(card,['Kanat / bölme','Açma kolu']);
    handles.forEach(panel=>add([(module==='balcony'?'K':'B')+panel.id,ProfilXMontage.handleLabels[explicitHandle(frame,panel.id)]]));
   }
   if(!system)continue;
   let result;
   try{result=calculate(frame,module,system,d);}
   catch(error){named(card,'p',error.message).className='fabrication-note';continue;}
   const sashById=new Map(result.sashes.map(item=>[item.id,item]));
   const glassById=new Map(result.glasses.map(item=>[item.id,item]));
   if(result.sashes.length||result.glasses.length) {
    named(card,'h3',module==='balcony'?'Kanat ve cam ölçüleri':'Bölme, kanat ve cam kesim ölçüleri');
    const add=table(card,[module==='balcony'?'Kanat':'Bölme','Kanat profil eni','Kanat boyu','Cam eni','Cam boyu']);
    d.panels.forEach(p=>{
     const sash=sashById.get(p.id),glass=glassById.get(p.id);
     add([(module==='balcony'?'K':'B')+p.id,sash?size(sash.w):'—',sash?.h!=null?size(sash.h):'—',
      glass?size(glass.w):'—',glass?size(glass.h):'—']);
    });
   }
   if(result.pieces.length) {
    named(card,'h3','Kesim listesi');
    const hasAngles=result.pieces.some(cut=>cut.angles?.some(a=>a!==''&&a!=null));
    const add=table(card,['Profil','Parça','Kesim (mm)','Adet',...(hasAngles?['Sol / sağ açı']:[])]);
    result.pieces.forEach(cut=>{
     const angles=cut.angles??[];
     const angle=value=>value==null||value===''?'—':number(value)+'°';
     add([cut.code,cut.label,number(cut.l),String(cut.qty),...(hasAngles?[angle(angles[0])+' / '+angle(angles[1])]:[])]);
     all.push({...cut,frame:i+1});
    });
   }
   for(const note of result.notes)named(card,'p',note).className='fabrication-note';
  }
  if(!system)return;
  if(frames.some(({d,i})=>i&&d.turn)) {
   named(summary,'p','Dönüş, bağımsız kasaların plandaki yerleşim açısıdır. Birleşim ve açılı kasa profili kesimleri bu hesaba dahil değildir.').className='fabrication-note';
  }
  if(!all.length)return;
  const optimization=named(wrap,'section');optimization.className='sheet workshop-optimization';
  named(optimization,'h2','Profil bazında stok ve kesim optimizasyonu');
  try {
   const groups=pack(all,Number(current.stock),Number(current.kerf));
   const total=groups.reduce((sum,{bars})=>sum+bars.length,0);
   named(optimization,'p',total+' boy × '+size(current.stock)+' · Testere '+size(current.kerf)+' / kesim');
   for(const {code,bars,tooLong,optimal} of groups) {
    const group=named(optimization,'div');group.className='stock-group';
    named(group,'h3',code+' · '+bars.length+' boy × '+size(current.stock));
    if(!optimal)named(group,'small','Bulunan en iyi yerleşim');
    else if(bars.length)named(group,'small','Asgari stok adedi');
    if(bars.length)named(group,'p','Toplam kalan: '+size(bars.reduce((sum,bar)=>sum+bar.left,0)/100));
    const assets=window.ProfilXSections||{};
    const asset=assets[code];
    if(asset) {
     const image=named(group,'img');image.src=asset;image.alt=code+' · katalog kesiti';image.className='section-image';
    }
    for(const cut of tooLong)named(group,'p','Stok boyunu aşıyor · Kasa '+cut.frame+' · '+cut.label+' · '+size(cut.l)).className='fabrication-note';
    bars.forEach((bar,i)=>{
     const stock=named(group,'div');stock.className='stock-line';
     named(stock,'p','Boy '+(i+1)+' · Kalan '+size(bar.left/100));
     const g=graph(stock,660,22,'Boy '+(i+1)+' kesim sırası');
     svg(g,'rect',{x:0,y:1,width:660,height:20,fill:'#eef3f5',stroke:'#35566d'});
     let start=0;
     bar.pieces.forEach((piece,j)=>{
      svg(g,'rect',{x:start,y:1,width:660*piece.l/current.stock,height:20,
       fill:j%2?'#a3d9d4':'#76afd0',stroke:'#35566d','stroke-width':0.7});
      start+=660*(piece.l+Number(current.kerf))/current.stock;
     });
     named(stock,'small',bar.pieces.map(p=>'K'+p.frame+' · '+size(p.l)).join('  /  '));
    });
   }
  }catch(error){named(optimization,'p',error.message).className='fabrication-note';}
 }
 function open(type,saved=null) {
  if(!systems[type])return;
  clearProjectTools();
  if(active&&type===module&&!saved){view('drawing',false);drawControls();render();return;}
  module=type;active=true;geometry=[];view('drawing',false);resetCamera();
  mountProjectTools();
  $('projectionElevation').click();
  try{current=saved||JSON.parse(localStorage.getItem('profilx-workshop-'+type));}catch(error){current=null;}
  if(!current?.frames?.length)current=initial(type);
  undo.length=redo.length=0;drawControls();render();
 }
 function shift(offset) {
  mutate(()=>{
   const i=current.selected,j=i+offset;
   const frames=current.frames;
   [frames[i],frames[j]]=[frames[j],frames[i]];
   current.selected=j;
  });
 }
 function mountProjectTools() {
  const root=$('projectToolsBody');
  root.replaceChildren();
  $('projectTools').open=false;
  clearProjectTools=ProjectTools.mount(root,()=>{
   const selected=geometry[current.selected];
   if(!selected)return null;
   const {frame,d,i}=selected;
   const system=findSystem(module,current);
   return {
    index:i+1,title:current.title,d,system,hasRail:module==='balcony'||Boolean(system?.sliding),
    calculate:model=>calculate(model,module,system,dimensions(model,module,system)),
    frame:{
     model:frame,saved:frame.projectTools||{},
     apply:model=>mutate(()=>{current.frames[i]=model;}),
     save:values=>{
      const updated={...frame.projectTools,...values};
      const previous=frame.projectTools;
      frame.projectTools=updated;
      try{localStorage.setItem('profilx-workshop-'+module,JSON.stringify(current));}
      catch(error){frame.projectTools=previous;throw Error('Proje kaydedilemedi. Cihaz depolamasını kontrol edin.');}
     }
    }
   };
  },module==='balcony'?['outline','motion','assembly','revision']:['assembly','revision']);
 }
 function init(showModels) {
  initStage();
  clearProjectTools=()=>{};
  const appendTurn = angle => mutate(()=>{
   const frame=JSON.parse(JSON.stringify(current.frames[current.selected]));
   frame.turn=angle;
   current.frames.splice(++current.selected,0,frame);
  });
  $('caseL').onclick=()=>appendTurn(90);$('caseR').onclick=()=>appendTurn(-90);
  $('drawingTemplates').onclick=()=>{
   const balcony=module==='balcony';
   const brand=findSystem(module,current);
   const examples=balcony?[
    ['Düz balkon · 6 kanat · sola',[[3300,6,0,true]]],
    ['Düz balkon · 8 kanat · sağa',[[4160,8,0,false]]],
    ['Düz balkon · 6 kanat · iki yana',[[3480,6,0,true,['foldL','foldL','foldL','foldR','foldR','foldR']]]],
    ['L balkon · 6 kanat · sağ dönüş',[[2200,4,0,true],[1060,2,90,false]]],
    ['L balkon · 8 kanat · sol dönüş',[[2670,5,0,false],[1620,3,-90,true]]],
    ['U balkon · 8 kanat · iki yana',[[1040,2,0,true],[2300,4,90,true,['foldL','foldL','foldR','foldR']],[1040,2,90,false]]],
    ['U balkon · 6 kanat · sağa',[[1100,2,0,false],[1300,2,-90,false],[1100,2,-90,false]]]
   ].map(([label,sides])=>{
    const frames=sides.map(([w,c,turn,left,panelMotions])=>({...createFrame(module),w,h:2050,c,turn,left,
     panelMotions:Object.fromEntries((panelMotions||[]).map((value,i)=>[i+1,value]))}));
    return {label,frames,w:frames[0].w*10,h:20500,c:frames[0].c,r:1,
     plan:frames.length>1?planPoints(frames.map(frame=>({d:frame}))):null};
   }):[
    ['Tek kanat pencere',850,1220,1,1,1n],
    ['Sabit yan ışıklı kapı',1540,2240,2,1,2n],
    ['Üstte sabit, altta çift kanat',1840,2040,2,2,12n],
    [brand?.sliding?'Dört bölmeli sürme cephe':'Dört bölmeli vitrin',3180,2160,4,1,10n],
    [module==='aldox'?'Aldox · eğimli üst ışıklık':'Eğimli üst ışıklık',1680,1830,2,2,8n,9]
   ].map(([label,w,h,c,r,mask,head=0])=>({label,w:w*10,h:h*10,c,r,mask,head}));
   showModels(module,examples,model=>mutate(()=>{
    if(model.frames){
     current.frames=model.frames;
     current.selected=0;
     if(brand?.fixedPanels&&model.frames.some(frame=>frame.c!==brand.fixedPanels))current.brand='';
     return;
    }
    const frame=current.frames[current.selected];
    Object.assign(frame,{w:model.w/10,h:model.h/10,c:model.c,r:model.r,head:model.head,sill:0,columns:[],rows:[],open:[],panelHandles:{}});
    for(let i=0;i<model.c*model.r;i++)if(model.mask&(1n<<BigInt(i)))frame.open.push(i+1);
   }));
  };
  $('drawingProductionReport').onclick=()=>view('manufacturing');
  $('workshopPreview').onclick=()=>{
   try{openWorkshopPreview(projectDrawing(module,current));}
   catch(error){const status=$('workshopStatus');status.hidden=false;status.textContent=error.message;}
  };
  $('caseAdd').onclick=()=>mutate(()=>{
   const frame=createFrame(module);
   const fixedPanels=findSystem(module,current)?.fixedPanels;
   if(fixedPanels)frame.c=fixedPanels;
   current.frames.push(frame);current.selected=current.frames.length-1;
  });
  $('caseDuplicate').onclick=()=>mutate(()=>{
   const frame=JSON.parse(JSON.stringify(current.frames[current.selected]));
   current.frames.splice(++current.selected,0,frame);
  });
  $('caseRemove').onclick=()=>mutate(()=>{
   current.frames.splice(current.selected,1);current.selected=Math.min(current.selected,current.frames.length-1);
  });
  $('caseBefore').onclick=()=>shift(-1);$('caseAfter').onclick=()=>shift(1);
  $('drawingUndo').onclick=()=>history(undo,redo);$('drawingRedo').onclick=()=>history(redo,undo);
  $('drawingCatalog').onclick=()=>{
   const system=findSystem(module,current);
   if(system) {
    if(window.ProfilX)window.ProfilX.catalog(system.url);
    else window.open(system.url,'_blank','noopener,noreferrer');
   }
  };
  const saveToHistory=()=>{
   if(!current?.frames?.length)return;
   if(window.ProfilX?.saveOperation)window.ProfilX.saveOperation(module,current.title,JSON.stringify(current));
   else ProfilXProjects.saveWebDrawing(module,current).catch(error=>{
    const status=$('workshopStatus');status.hidden=false;status.textContent=error.message;
   });
  };
  $('saveWorkshopHistory').onclick=saveToHistory;
  $('workshopPdf').onclick=()=>{
   if(window.ProfilX){saveToHistory();window.ProfilX.print('OptiProfil '+labels[module]);}
   else window.print();
  };
 }
 function importSize(w,h) {
  if(!active)return;
  mutate(()=>{
   const frame=current.frames[current.selected];frame.w=Number(w);frame.h=Number(h);
   frame.columns=[];frame.rows=[];
  });
 }
 function catalogProfiles() {
  const profiles=Object.values(systems).flat().flatMap(system=>{
   const codes=[...new Set([...(system.profiles||[]),...(system.codes||[])])];
   return (codes.length?codes:[system.id]).map(code=>({
    code,name:system.title,brand:system.title,url:system.url,
    image:window.ProfilXSections?.[code]||window.ProfilXExtraSections?.[code]
   }));
  });
  return [...ShopTools.tema,...profiles,{
   code:'Tiara Twin',name:'Ara kapak · kanat · ray',brand:'Albert Genau',
   url:'https://www.albertgenau.com/upload/Node/28583/files/Dimension_Chart_23_AG%2B1.pdf'
  }];
 }
 function projectDrawing(type,state,name=''){
  if(!systems[type]||!Array.isArray(state?.frames)||!state.frames.length)throw Error('Bu çizim okunamadı.');
  const system=findSystem(type,state);
  const frames=[],parts=[],glass=[],warnings=[];
  state.frames.forEach((frame,i)=>{
   const d=dimensions(frame,type,system), label='Kasa '+(i+1);
   const panelSetup=Object.fromEntries(d.panels.map(p=>[p.id,{motion:type==='balcony'
    ?frame.panelMotions?.[p.id]||(frame.left?'foldL':'foldR')
    :p.opening?(system?.sliding?(frame.left?'slideL':'slideR'):(frame.left?'swingL':'swingR')):'fixed',
    handle:explicitHandle(frame,p.id)}]));
   frames.push({name:label,width:d.w,height:d.h,rightHeight:round(d.rightH),turn:d.turn,columns:d.c,rows:d.r,panelSetup});
   try{
    const result=calculate(frame,type,system,d);
    for(const pane of result.glasses)
     glass.push({name:label+' · Cam '+pane.id,width:pane.w,height:pane.h,qty:1});
    for(const cut of result.pieces.filter(item=>item.material==='profile')){
     const angles=cut.angles?.filter(value=>value!==''&&value!=null).map(value=>value+'°').join(' / ');
     parts.push({code:cut.code,name:label+' · '+cut.label+(angles?' · '+angles:''),length:cut.l,
      qty:cut.qty,stock:state.stock||system?.stock||''});
    }
    if(!result.glasses.length)warnings.push(label+' için siparişe hazır cam ölçüsü bulunmuyor.');
   }catch(error){warnings.push(label+' · '+error.message);}
  });
  const first=frames[0],title=name||state.title||labels[type];
  return {name:title,system:({balcony:'folding',aldox:'aldox',c60:'c60'})[type]||type,series:system?.title||'',drawingName:title,
   source:title+(system?' · '+system.title:''),width:first.width,height:first.height,panels:first.columns,
   kerf:state.kerf??3,frames,parts,glass,panelSetup:first.panelSetup,productionSource:system?.url,
   ...(/^#[0-9a-f]{6}$/i.test(state.color)?{color:state.color}:{}),drawingWarning:warnings.join(' ')};
 }
 function newDrawing(type,brand,series,automaticOnly=false){
  const state=initial(type);
  state.brand=brand;
  if(brand==='custom')state.customSeries=series;
  const system=findSystem(type,state);
  if(!system||(automaticOnly&&!supportsAutomatic(type,system)))throw Error('Bu marka / seri için otomatik profil kesimi yok.');
  state.automaticOnly=automaticOnly;
  state.stock=system.stock||state.stock;
  if(system.fixedPanels)state.frames[0].c=system.fixedPanels;
  return state;
 }
 return {open,init,importSize,catalogProfiles,projectDrawing,pack,newDrawing,
  drawingBrands:(type,automaticOnly=false)=>(systems[type]||[]).filter(item=>!automaticOnly||supportsAutomatic(type,item)),projectContext:()=>active?{title:current.title}:null};
})();
