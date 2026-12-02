'use strict';

const ProjectTools = (() => {
 const titles = {
  outline:'Eğri Balkon Çizimi', motion:'Balkon Açılım Simülatörü',
  assembly:'Patlatılmış Montaj Çizimi', revision:'Ölçü Revizyonu',
  service:'Giyotin Servis Asistanı', screen:'Sürme Cam ve Plise Birlikte Çizim'
 };
 const mm = new Intl.NumberFormat('tr-TR',{maximumFractionDigits:2});
 const number = v => mm.format(v);
 const distance = (a,b) => Math.hypot(b[0]-a[0],b[1]-a[1]);
 const node = (parent,tag,value) => {
  const el = document.createElement(tag);
  if(value != null) el.textContent=value;
  parent.append(el);
  return el;
 };
 const button = (parent,title,action) => {
  const el=node(parent,'button',title);
  el.type='button';
  el.onclick=action;
  return el;
 };
 function field(parent,title,value,options={}) {
  const label=node(parent,'label',title);
  const input=node(label,options.multiline?'textarea':'input');
  if(!options.multiline) input.type=options.numeric?'number':'text';
  if(options.numeric){input.step='any';input.inputMode='decimal';}
  input.value=value ?? '';
  return input;
 }
 function select(parent,title,options) {
  const input=node(node(parent,'label',title),'select');
  for(const [value,label] of options) node(input,'option',label).value=value;
  return input;
 }
 function measure(input,min=0,max=100000) {
  const value=input.valueAsNumber;
  if(!Number.isFinite(value)||value<min||value>max) throw Error('Girilen ölçüleri kontrol edin.');
  return value;
 }
 function drawing(parent,bounds,label) {
  const svg = document.createElementNS('http://www.w3.org/2000/svg','svg');
  svg.setAttribute('viewBox',bounds.join(' '));
  svg.setAttribute('role','img');
  svg.setAttribute('aria-label',label);
  parent.append(svg);
  return (tag,attrs,message) => {
   const item=document.createElementNS(svg.namespaceURI,tag);
   for(const [k,v] of Object.entries(attrs))item.setAttribute(k,v);
   if(message!=null)item.textContent=message;
   svg.append(item);
   return item;
  };
 }
 function line(draw,a,b,color,width=4) {
  return draw('line',{x1:a[0],y1:a[1],x2:b[0],y2:b[1],stroke:color,'stroke-width':width});
 }
 function polygon(draw,points,fill,stroke='#77e6ff',width=2) {
  return draw('polygon',{points:points.map(p=>p.join(',')).join(' '),fill,stroke,'stroke-width':width});
 }
 function caption(draw,x,y,message,size=14) {
  return draw('text',{x,y,fill:'#edfaff','font-size':size,'text-anchor':'middle'},message);
 }
 function grid(parent,headers,rows) {
  const scroll=node(parent,'div');scroll.className='project-tools-table';
  const table=node(scroll,'table'), head=node(node(table,'thead'),'tr'),body=node(table,'tbody');
  headers.forEach(h=>node(head,'th',h).scope='col');
  for(const row of rows){
   const tr=node(body,'tr');
   row.forEach(value=>node(tr,'td',value));
  }
 }
 function saveAndClose(parent,write,close) {
  try{write();close();}
  catch(error){node(parent,'p',error.message).setAttribute('role','alert');}
 }
 function form(panel,title,update) {
  const inputs=node(panel,'div');inputs.className='project-tools-fields';
  const controls=node(panel,'div');controls.className='project-tools-actions';
  const result=node(panel,'div');result.setAttribute('aria-live','polite');
  const refresh=()=>{
   result.replaceChildren();
   try{update(result);}
   catch(error){result.replaceChildren();node(result,'p',error.message);}
  };
  button(controls,title,refresh);
  return {inputs,refresh};
 }
 function outline(panel,{frame,d},close) {
  const start=[[0,0],[d.w,d.headRise],[d.w,d.h+d.sillRise],[0,d.h]];
  const {inputs,refresh}=form(panel,'Köşeleri hesapla',result=>{
   const points=corners.map(row=>row.map(input=>measure(input,-100000)));
   const turns=points.map((a,i)=>{
    const b=points[(i+1)%4],c=points[(i+2)%4];
    return (b[0]-a[0])*(c[1]-b[1])-(b[1]-a[1])*(c[0]-b[0]);
   });
   if(!turns.every(v=>v>0)&&!turns.every(v=>v<0))throw Error('Sol üstten başlayıp köşeleri sırayla girin. Dört kenar dışbükey bir açıklık oluşturmalı.');
   const xs=points.map(p=>p[0]),ys=points.map(p=>p[1]);
   const spanX=Math.max(...xs)-Math.min(...xs),spanY=Math.max(...ys)-Math.min(...ys),scale=360/Math.max(spanX,spanY);
   const draw=drawing(result,[0,0,440,440],'Açıklığın dört köşesi ve çaprazları');
   const plotted=points.map(([x,y])=>[40+(x-Math.min(...xs))*scale,40+(y-Math.min(...ys))*scale]);
   polygon(draw,plotted,'#163e59');
   for(const [i,j] of [[0,2],[1,3]])line(draw,plotted[i],plotted[j],'#f5cc77',1.5);
   plotted.forEach(([x,y],i)=>caption(draw,x,y-9,String(i+1)));
   grid(result,['Kenar','Boy (mm)','Başlangıç iç açısı'],points.map((p,i)=>{
    const b=points[(i+1)%4],a=points[(i+3)%4];
    const cosine=((a[0]-p[0])*(b[0]-p[0])+(a[1]-p[1])*(b[1]-p[1]))/(distance(p,a)*distance(p,b));
    return [['Üst','Sağ','Alt','Sol'][i],number(distance(p,b)),number(Math.acos(Math.max(-1,Math.min(1,cosine)))*180/Math.PI)+'°'];
   }));
   node(result,'p','Çapraz 1–3: '+number(distance(points[0],points[2]))+' mm · Çapraz 2–4: '+number(distance(points[1],points[3]))+' mm');
   node(result,'p','L, U veya çok köşeli balkon için çizim ekranında kasaları ekleyin. Birleşimleri Üstten plan ekranında görün.');
   button(result,'Köşeleri bu kasaya kaydet',()=>saveAndClose(result,()=>frame.save({outline:points}),close));
  });
  const corners=(frame.saved.outline||start).map(([x,y],i)=>{
   const name=['Sol üst','Sağ üst','Sağ alt','Sol alt'][i];
   return [field(inputs,name+' X (mm)',x,{numeric:true}),field(inputs,name+' Y (mm)',y,{numeric:true})];
  });
  refresh();
 }
 function motion(panel,{d,frame}) {
  const {inputs,refresh}=form(panel,'Açılımı göster',result=>{
   const count=measure(panels,2,24),w=d.w,pitch=w/count;
   const folded=mode.value==='fold',units=folded?count:measure(rails,2,count);
   if(!Number.isInteger(count)||!Number.isInteger(units)) throw Error('Kanat ve ray sayılarını tam sayı olarak girin.');
   const stack=measure(depth,0,w);
   const f=Number(position.value)/100;
   const left=side.value==='left', reflect=x=>left?x:w-x;
   const scale=540/w,y=135;
   const xy=(x,dy)=>[30+reflect(x)*scale,y+dy];
   const draw=drawing(result,[0,0,600,440],'Kanatların üstten açılım görünüşü');
   line(draw,[30,y],[570,y],'#738ca0',5);
   let occupied=0;
   const stackPitch=folded?stack/count:Math.max(pitch,stack)/units;
   const panelGap=Math.max(pitch,stack);
   for(let i=0;i<count;i++){
    const lane=i%units, bank=Math.floor(i/units);
    const target=folded?i*stackPitch:bank*panelGap+(lane/units)*Math.max(0,stack-pitch);
    const start=(1-f)*i*pitch+f*Math.min(w-pitch,target);
    const delta=folded?pitch*Math.cos(f*Math.PI/2):pitch;
    const laneOffset=folded?0:lane*8;
    occupied=Math.max(occupied,start+delta);
    line(draw,xy(start,laneOffset),xy(start+delta,laneOffset+(folded?Math.sin(f*Math.PI/2)*pitch*scale:0)),'#75e2ff',4);
   }
   const obstacleStart=obstacle.value===''?null:measure(obstacle,0,w);
   if(obstacleStart!=null){
    const obstacleEnd=Math.min(w,obstacleStart+measure(obstacleSize,1,w));
    line(draw,xy(obstacleStart,-15),xy(obstacleEnd,-15),'#ff9979',6);
    const sweep=folded && f>0 ? w : occupied;
    node(result,'p',obstacleStart<sweep?'Engel, kanatların tahmini hareket bölgesiyle kesişiyor.':'Girilen engel, incelenen hareket bölgesinin dışında.');
   }
   node(result,'p','Tahmini açık geçiş: '+number(Math.max(0,w-occupied))+' mm. Yığılma ve ray ölçülerini kullandığınız sistemden girin.');
  });
  const mode=select(inputs,'Sistem',[['fold','Tiara Twin tipi katlanır'],['slide','Çok raylı sürme']]);
  const panels=field(inputs,'Kanat sayısı',d.c,{numeric:true});
  const rails=field(inputs,'Sürme ray sayısı',Math.min(d.c,3),{numeric:true});
  const side=select(inputs,'Toplanma yönü',[['left','Sol'],['right','Sağ']]);
  side.value=frame.model.left?'left':'right';
  const depth=field(inputs,'Toplanma genişliği (mm)',Math.min(150,d.w/2),{numeric:true});
  const obstacle=field(inputs,'Engel başlangıcı (toplanma kenarından mm)','',{numeric:true});
  const obstacleSize=field(inputs,'Engel genişliği (mm)',Math.min(80,d.w),{numeric:true});
  const position=field(inputs,'Açılma oranı',100);
  Object.assign(position,{type:'range',min:0,max:100,value:100});
  position.oninput=refresh;
  refresh();
 }
 function assembly(panel,{d,system,calculate,frame}) {
  const {inputs,refresh}=form(panel,'Parçaları göster',result=>{
   const draw=drawing(result,[0,0,640,405],'Ray, kasa, kanat, cam ve aksesuarların izometrik görünüşü');
   const points=[[0,0],[240,0],[240,180],[0,180]];
   const gap=Number(spacing.value);
   const project=([x,y],z)=>[190+x+z*.6-y*.32,132+y*.84-z*.48-x*.16];
   let report;
   try{report=calculate(frame.model);}catch(error){node(result,'p',error.message);}
   const cuts=report?.pieces||[];
   const layers=[
    ['Kasa','#5c9eb0',/kasa/i,0],
    ['Ray','#a8e1fc',/ray/i,1],
    ['Kanat','#62c8c0',/kanat/i,2],
    ['Cam','#327fc3',/cam/i,3],
    ['Aksesuar','#eead60',/teker|kilit|menteşe|kapak/i,4]
   ];
   const note=node(result,'p','Çizimde kasayı, rayı, kanadı, camı veya aksesuarı seçin.');
   const renderParts=(part,label,pattern)=>{
    const codes=[...new Set(cuts.filter(x=>pattern.test(x.label)&&x.code).map(x=>x.code))];
    note.textContent=label+(codes.length?' · Profil kodu: '+codes.join(', '):' · Bu parça için kayıtlı profil kodu yok.');
    part.setAttribute('aria-pressed','true');
   };
   for(const [name,color,pattern,index] of layers){
    const z=(index-2)*(gap+12),p=(x,y)=>project([x,y],z);
    const shapes={
     Kasa:[points,[[15,15],[225,15],[225,165],[15,165]]],
     Ray:[[[0,185],[240,185],[240,199],[0,199]]],
     Kanat:[[[22,20],[218,20],[218,160],[22,160]],[[30,28],[210,28],[210,152],[30,152]]],
     Cam:[[[38,36],[202,36],[202,144],[38,144]]],
     Aksesuar:[[[24,162],[40,162],[40,175],[24,175]],[[200,162],[216,162],[216,175],[200,175]]]
    };
    const group=draw('g',{tabindex:0,role:'button','aria-label':name,'aria-pressed':'false'});
    shapes[name].forEach((shape,i)=>{
     const part=polygon(draw,shape.map(([x,y])=>p(x,y)),i===0&&name!=='Kasa'&&name!=='Kanat'?color:'none',color,5);
     group.append(part);
    });
    const [x,y]=p(122,195);
    group.append(caption(draw,x,y+17,name,12));
    group.onclick=()=>{group.parentNode.querySelectorAll('g').forEach(g=>g.setAttribute('aria-pressed','false'));renderParts(group,name,pattern);};
    group.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();group.onclick();}};
   }
   node(result,'p',(system?.title||'Genel yerleşim')+' · '+d.c+' sütun · Montaj yerleşimi şematik gösterilir.');
  });
  const spacing=field(inputs,'Parçalar arası mesafe',75);
  Object.assign(spacing,{type:'range',min:0,max:125,value:75});
  spacing.oninput=refresh;
  refresh();
 }
 function revision(panel,{frame,d,calculate},close) {
  function snapshot(model){
   const report=calculate(model);
   const entries=new Map();
   for(const [i,cut] of report.pieces.entries()) entries.set('Kesim '+(i+1),[cut.code,cut.label,number(cut.l)+' mm × '+cut.qty].filter(Boolean).join(' · '));
   for(const glass of report.glasses)entries.set('Cam '+glass.id,number(glass.w)+' × '+number(glass.h)+' mm');
   return {entries,notes:report.notes};
  }
  const {inputs,refresh}=form(panel,'Eski ve yeni ölçüyü karşılaştır',result=>{
   const next={...frame.model,w:measure(width,1),h:measure(height,1)};
   const before=snapshot(frame.model),after=snapshot(next);
   const rows=[['Dış en',d.w,next.w],['Sol dış yükseklik',d.h,next.h]]
    .filter(([,a,b])=>a!==b).map(([label,a,b])=>[label,number(a)+' mm',number(b)+' mm']);
   for(const key of new Set([...before.entries.keys(),...after.entries.keys()])){
    const a=before.entries.get(key)||'—',b=after.entries.get(key)||'—';
    if(a!==b)rows.push([key,a,b]);
   }
   if(rows.length)grid(result,['Kalem','Mevcut','Revizyon'],rows);
   else node(result,'p','Ölçü değişikliği yok.');
   if(!before.entries.size&&!after.entries.size)node(result,'p','İmalat farklarını görmek için hesap kuralları bulunan bir marka/seri seçin.');
   for(const note of new Set([...before.notes,...after.notes]))node(result,'p',note);
   if(rows.length){
    const apply=button(result,'Bu ölçüleri çizime uygula',()=>{frame.apply(next);close();});
    for(const input of [width,height])input.oninput=()=>{apply.disabled=true;};
   }
  });
  const width=field(inputs,'Yeni dış en (mm)',d.w,{numeric:true});
  const height=field(inputs,'Yeni dış yükseklik (mm)',d.h,{numeric:true});
  refresh();
 }
 function service(panel,{frame,d}){
  const inputs=node(panel,'div');inputs.className='project-tools-fields';
  const records=node(panel,'div'),status=node(panel,'p');status.setAttribute('role','status');
  const model=field(inputs,'Motor modeli',frame.saved.motor);
  const fault=field(inputs,'Belirti / arıza','',{multiline:true});
  const action=field(inputs,'Yapılan işlem ve sonuç','',{multiline:true});
  const manual=field(inputs,'Üretici talimatı / bağlantısı',frame.saved.manual);
  const history=[...(frame.saved.service||[])];
  const manualLink=node(inputs,'a','Üretici talimatını aç');
  manualLink.target='_blank';manualLink.rel='noopener noreferrer';
  function refreshManual(){
   manualLink.hidden=true;
   try{
    const url=new URL(manual.value.trim());
    if(url.protocol!=='https:'||url.username||url.password)return;
    manualLink.href=url.href;
    manualLink.hidden=false;
   }catch(error){}
  }
  manualLink.onclick=event=>{
   if(window.ProfilX?.serviceManual){event.preventDefault();window.ProfilX.serviceManual(manualLink.href);}
  };
  manual.oninput=refreshManual;refreshManual();
  if(!model.value)model.placeholder='Marka ve model';
  const show=()=>{
   records.replaceChildren();
   if(history.length)grid(records,['Tarih','Motor','Ölçü','Belirti','Yapılan işlem','Talimat'],history.map(item=>[
    new Date(item.date).toLocaleString('tr-TR'),item.motor,item.size,item.fault,item.action,item.manual
   ]));
   else node(records,'p','Bu kasa için servis kaydı yok.');
  };
  button(inputs,'Servis kaydı ekle',()=>{
   if(!model.value.trim()||!fault.value.trim()){status.textContent='Motor modelini ve belirtiyi girin.';return;}
   const item={date:new Date().toISOString(),motor:model.value.trim(),fault:fault.value.trim(),action:action.value.trim(),
    manual:manual.value.trim(),size:number(d.w)+' × '+number(d.h)+' mm'};
   try{frame.save({motor:item.motor,manual:item.manual,service:[item,...history]});}
   catch(error){status.textContent=error.message;return;}
   history.unshift(item);fault.value='';action.value='';status.textContent='Servis kaydı eklendi.';show();
  });
  show();
 }
 function screen(panel,{frame,d},close){
  const {inputs,refresh}=form(panel,'Ray ve kol çakışmasını kontrol et',result=>{
   const w=d.w;
   const checked=systems.map(s=>Object.fromEntries(Object.entries(s).map(([key,input])=>[key,input.value])));
   const values=systems.map(({side,stack,rail,depth,handle,reach})=>{
    const x=measure(stack,1,w),y=measure(rail,-10000,10000),band=measure(depth,1,10000),handleX=measure(handle,0,w),extension=measure(reach,0,10000);
    return {from:side.value==='left'?0:w-x,to:side.value==='left'?x:w, min:y-band/2,max:y+band/2,handleX,extension};
   });
   const [a,b]=values;
   const ymin=Math.min(...values.map(s=>s.min-s.extension)),ymax=Math.max(...values.map(s=>s.max+s.extension));
   const y=v=>40+(v-ymin)*140/Math.max(1,ymax-ymin);
   const x=v=>35+v*530/w;
   const draw=drawing(result,[0,0,600,225],'Sürme cam ve plise sineklik üstten ray yerleşimi');
   for(const [i,s] of values.entries()){
    const color=i?'#f1bd67':'#7af0e8';
    draw('rect',{x:x(0),y:y(s.min),width:530,height:y(s.max)-y(s.min),fill:color,opacity:.2});
    draw('rect',{x:x(s.from),y:y(s.min),width:x(s.to)-x(s.from),height:Math.max(2,y(s.max)-y(s.min)),fill:color,opacity:.8});
    line(draw,[x(s.handleX),y(s.min-s.extension)],[x(s.handleX),y(s.max+s.extension)],color,3);
   }
   const overlap=(a1,a2,b1,b2)=>Math.max(a1,b1)<Math.min(a2,b2);
   const hits=(handle,other)=>handle.handleX>=0&&handle.handleX<=w&&overlap(handle.min-handle.extension,handle.max+handle.extension,other.min,other.max);
   grid(result,['Kontrol','Sonuç'],[
    ['Raylar',overlap(a.min,a.max,b.min,b.max)?'Ray derinlikleri kesişiyor':'Ayrı'],
    ['Toplanma bölgeleri',overlap(a.from,a.to,b.from,b.to)?'Aynı geçiş bölgesine taşıyor':'Ayrı'],
    ['Kollar',hits(a,b)||hits(b,a)?'Kol çıkıntısı diğer rayın alanına giriyor':'Ayrı']
   ]);
   const save=button(result,'Yerleşimi bu kasaya kaydet',()=>saveAndClose(result,()=>frame.save({screen:checked}),close));
   for(const system of systems)for(const input of Object.values(system))input.oninput=()=>{save.disabled=true;};
  });
  const systems=['Sürme cam','Plise sineklik'].map((name,i)=>{
   const section=node(inputs,'fieldset');node(section,'legend',name);
   const saved=frame.saved.screen?.[i]||{};
   const side=select(section,'Toplanma tarafı',[['left','Sol'],['right','Sağ']]);side.value=saved.side||(i?'right':'left');
   return {side,stack:field(section,'Toplanma genişliği (mm)',saved.stack??d.w/(i?8:3),{numeric:true}),
    rail:field(section,'Ray ekseni (mm)',saved.rail??i*65,{numeric:true}),
    depth:field(section,'Ray derinliği (mm)',saved.depth??(i?25:55),{numeric:true}),
    handle:field(section,'Kol konumu, soldan (mm)',saved.handle??d.w/2,{numeric:true}),
    reach:field(section,'Kol çıkıntısı (mm)',saved.reach??25,{numeric:true})};
  });
  refresh();
 }
 function mount(root,getContext) {
  const menu=node(root,'div');menu.className='project-tools-actions';
  const panel=node(root,'section');
  let selected='';
  const actions={outline,motion,assembly,revision,service,screen};
  const close=()=>{selected='';panel.replaceChildren();};
  function open(id){
   if(selected===id){close();return;}
   selected=id;panel.replaceChildren();
   const context=getContext();
   node(panel,'h3',titles[id]);
   if(!context){node(panel,'p','Önce seçili kasanın ölçülerini düzeltin.');return;}
   node(panel,'p','Kasa '+context.index+(context.title?' · '+context.title:''));
   actions[id](panel,context,close);
  }
  for(const [id,title] of Object.entries(titles))button(menu,title,()=>open(id));
  return close;
 }
 return {mount};
})();
