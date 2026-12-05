/* Global ProfilXProjects: project editor shared by Android and web. */
const ProfilXProjects = (() => {
 const systems = {
  folding: 'Katlanır cam balkon', sliding: 'Sürme cam balkon', guillotine: 'Giyotin cam balkon',
  tam: 'Tam Balkon · Vertiflex Clean Twin', pergola: 'Pergole', glassRoof: 'Cam tavan (sabit)', composite: 'Kompozit çizimi',
  bio: 'Biyoklimatik pergole', aldox: 'Aldox doğrama', c60: 'C60 kapı / pencere',
  pvc: 'PVC doğrama', thermal: 'Isı yalıtımlı doğrama', wind: 'Rüzgâr kırıcı',
  screenFixed: 'Sabit sineklik', screenSlide: 'Sürme sineklik', screenHinged: 'Menteşeli sineklik',
  screenPleated: 'Plise sineklik', screenRoll: 'Stor sineklik'
 };
 const isScreen = system => system.startsWith('screen');
 const roofs = new Set(['pergola', 'glassRoof', 'bio']);
 const glazing = {
  clear: {name:'Şeffaf',rgb:[.45,.83,.93],alpha:.38}, fume: {name:'Füme',rgb:[.35,.42,.48],alpha:.68},
  bronze: {name:'Bronz',rgb:[.71,.48,.28],alpha:.62}, green: {name:'Yeşil',rgb:[.27,.65,.51],alpha:.58},
  blue: {name:'Mavi',rgb:[.29,.54,.79],alpha:.62}, matte: {name:'Mat',rgb:[.83,.90,.92],alpha:.86}
 };
 const glassFinish = () => glazing[project.glassColor]||glazing.clear;
 const glassTint = () => {
  const {rgb,alpha}=glassFinish();
  return 'rgba('+rgb.map(value=>Math.round(value*255)).join(',')+','+alpha+')';
 };
 const $ = id => document.getElementById(id);
 const el = (tag, text, parent) => {
  const node = document.createElement(tag);
  if (text != null) node.textContent = text;
  if (parent) parent.append(node);
  return node;
 };
 const tr = new Intl.NumberFormat('tr-TR', {maximumFractionDigits: 2});
 const fmt = n => tr.format(n);
 const newId = () => {
  if(crypto.randomUUID)return crypto.randomUUID();
  const bytes=crypto.getRandomValues(new Uint8Array(16));
  bytes[6]=(bytes[6]&15)|64;bytes[8]=(bytes[8]&63)|128;
  const hex=Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');
  return [hex.slice(0,8),hex.slice(8,12),hex.slice(12,16),hex.slice(16,20),hex.slice(20)].join('-');
 };
 const defaults = () => ({
  id: newId(), name: '', customer: '', system: 'folding', series: '', width: 3000,
  height: 2400, depth: 2500, panels: 3, supports: 1, color: '#3e4b53', kerf: 3,
  source: '', drawingName: '', drawingWarning: '', frames: [], glassColor: 'clear',
  glassUnit: 'single', layoutRows: 1, panelSetup: {}, screenSizing: {}, screenMesh: null,
  parts: [], glass: [], photo: '', corners: [], approval: null
 });
 let project, image = null, drawAngle = -0.52, dragging = null, requestId = 0, webOwner = null;
 let studioStep=0, motion={open:{},blind:{},tilt:{}}, motionFrame=0, selectedPane=0, hitPolygons=[];
 let liveStream=null, liveTicket=0, cameraOffset=[0,0], cameraDrag=null, clipUrl='', clipBlob=null, clipJob=null;
 const overlayBuffer=document.createElement('canvas');
 overlayBuffer.width=760;overlayBuffer.height=460;
 const requests = new Map();
 const status = message => { $('studioStatus').textContent = message; };
 const screenFields={xCode:'studioScreenXCode',yCode:'studioScreenYCode',xPay:'studioScreenXPay',
  yPay:'studioScreenYPay',meshX:'studioScreenMeshX',meshY:'studioScreenMeshY',stock:'studioScreenStock',qty:'studioScreenQty'};
 const fields = {
  name: 'studioName', customer: 'studioCustomer', system: 'studioSystem', series: 'studioSeries',
  width: 'studioWidth', height: 'studioHeight', depth: 'studioDepth', panels: 'studioPanels',
  supports: 'studioSupports', color: 'studioColor', kerf: 'studioKerf', glassColor: 'studioGlassColor',
  glassUnit:'studioGlassUnit', layoutRows:'studioRows'
 };
 const number = (v, label, min, max, integer = false) => {
  if (v === '' || v == null) throw Error(label + ' girin.');
  const n = Number(v);
  if (!Number.isFinite(n) || n < min || n > max || integer && !Number.isInteger(n))
   throw Error(label + ' için geçerli bir değer girin.');
  return n;
 };
 const isVertical=()=>['guillotine','tam','screenRoll'].includes(project.system);
 function dims() {
  const result={
   w: number(project.width, 'Genişlik', 100, project.drawingName ? 100000 : 50000) / 1000,
   h: number(project.height, 'Yükseklik', 100, project.drawingName ? 100000 : 15000) / 1000,
   d: roofs.has(project.system) ? number(project.depth, 'Açılım derinliği', 100, 30000) / 1000 : 0.09,
   n: number(project.panels, roofs.has(project.system) ? 'Panel sayısı' : 'Kanat / bölüm sayısı', 1, 48, true),
   b: roofs.has(project.system) ? number(project.supports, 'Modül sayısı', 1, 8, true) : 1,
   rows: isVertical()||roofs.has(project.system)?1:number(project.layoutRows,'Panel sıra sayısı',1,12,true)
  };
  if(result.rows*result.n>144)throw Error('En fazla 144 panel tanımlanabilir. Sıra veya sütun sayısını azaltın.');
  return result;
 }
 const boxes=(frame={})=>ProfilXMontage.geometry(project,dims(),frame);
 const vertices=box=>ProfilXMontage.vertices(box);
 const faces=[[0,1,2,3],[4,7,6,5],[0,4,5,1],[3,2,6,7],[1,5,6,2],[0,3,7,4]];
 function renderModel(canvas, frame=motion, options={}){
  const ctx=canvas.getContext('2d'), W=canvas.width,H=canvas.height;
  ctx.clearRect(0,0,W,H);
  if(!options.transparent){ctx.fillStyle='#0d2531';ctx.fillRect(0,0,W,H);}
  const dim=dims(),{w,h,d}=dim,c=Math.cos(drawAngle),s=Math.sin(drawAngle);
  const projectPoint=([x,y,z])=>[c*(x-w/2)-s*(z-d/2),-.82*y+.48*(s*(x-w/2)+c*(z-d/2)),s*x+c*z];
  const outline=vertices({x:0,y:0,z:0,a:w,c:h,e:d}).map(projectPoint);
  const xs=outline.map(p=>p[0]),ys=outline.map(p=>p[1]);
  const left=Math.min(...xs),top=Math.min(...ys),right=Math.max(...xs),bottom=Math.max(...ys);
  const scale=Math.min((W*.80)/(right-left),(H*.77)/(bottom-top))*(options.scale??1);
  const x0=(W-(right-left)*scale)/2+(options.offset?.[0]||0)*W;
  const y0=(H-(bottom-top)*scale)/2+(options.offset?.[1]||0)*H;
  const model=ProfilXMontage.geometry(project,dim,frame).flatMap(box=>{
   const points=vertices(box).map(projectPoint);
   return faces.map(face=>{
    const corners=face.map(i=>points[i]);
    return {corners,z:corners.reduce((sum,p)=>sum+p[2],0)/4,material:box.material,panel:box.panel};
   });
  });
  model.sort((a,b)=>b.z-a.z);
  const capture=canvas.id==='studioModel';
  if(capture)hitPolygons=[];
  for(const face of model){
   const points=face.corners.map(([x,y])=>[x0+(x-left)*scale,y0+(y-top)*scale]);
   ctx.beginPath();
   points.forEach(([x,y],i)=>ctx[i?'lineTo':'moveTo'](x,y));
   ctx.closePath();
   ctx.fillStyle=face.material===1?glassTint():face.material===2?'#e4e1d4':face.material===3?'#7b8685a8':project.color;
   ctx.fill();
   ctx.strokeStyle=face.material===1?'#99e7f2a0':face.material===2?'#eee8d1a0':'#c2e7eac0';ctx.stroke();
   if(capture&&face.panel)hitPolygons.push({panel:face.panel,points});
  }
  if(!options.transparent){
   ctx.fillStyle='#e2f4fa';ctx.font='15px system-ui';
   ctx.fillText(fmt(w*1000)+' × '+fmt(h*1000)+' mm'+(roofs.has(project.system)?' · açılım '+fmt(d*1000)+' mm':''),22,H-15);
  }
 }
 function hitPanel(x,y){
  for(let k=hitPolygons.length-1;k>=0;k--){
   const {panel,points}=hitPolygons[k];
   let inside=false;
   for(let i=0,j=points.length-1;i<points.length;j=i++){
    const [xi,yi]=points[i],[xj,yj]=points[j];
    if((yi>y)!==(yj>y)&&x<(xj-xi)*(y-yi)/(yj-yi)+xi)inside=!inside;
   }
   if(inside)return panel;
  }
  return null;
 }
 function drawPhotoInto(canvas, frame, markers){
  const ctx=canvas.getContext('2d'),W=canvas.width,H=canvas.height;
  ctx.clearRect(0,0,W,H);
  if(!image)return;
  const fit=Math.min(W/image.width,H/image.height),fw=image.width*fit,fh=image.height*fit;
  const ox=(W-fw)/2,oy=(H-fh)/2;
  ctx.fillStyle='#0d2531';ctx.fillRect(0,0,W,H);ctx.drawImage(image,ox,oy,fw,fh);
  const corners=project.corners.map(([x,y])=>[ox+x*fw,oy+y*fh]);
  if(corners.length===4){
   renderModel(overlayBuffer,frame,{transparent:true,scale:1.15});
   const [a,b,c,d]=corners,w=overlayBuffer.width,h=overlayBuffer.height;
   const triangle=(points,matrix)=>{
    ctx.save();ctx.beginPath();points.forEach(([x,y],i)=>ctx[i?'lineTo':'moveTo'](x,y));ctx.closePath();ctx.clip();
    ctx.transform(...matrix);ctx.drawImage(overlayBuffer,0,0);ctx.restore();
   };
   triangle([a,b,d],[(b[0]-a[0])/w,(b[1]-a[1])/w,(d[0]-a[0])/h,(d[1]-a[1])/h,a[0],a[1]]);
   triangle([b,c,d],[(c[0]-d[0])/w,(c[1]-d[1])/w,(c[0]-b[0])/h,(c[1]-b[1])/h,
    b[0]+d[0]-c[0],b[1]+d[1]-c[1]]);
  }
  if(markers){
   ctx.fillStyle='#f6fcff';ctx.font=Math.max(15,W/54)+'px system-ui';
   corners.forEach(([x,y],i)=>{ctx.beginPath();ctx.arc(x,y,6,0,Math.PI*2);ctx.fill();ctx.fillText(String(i+1),x+9,y-8);});
  }
 }
 function renderPhoto(frame=motion){
  const canvas=$('studioPhotoCanvas');canvas.hidden=!image;
  if(image)drawPhotoInto(canvas,frame,true);
 }
 function setPhoto(){
  image=null;
  if(!project.photo){renderPhoto();return;}
  const current=project.photo, next=new Image();
  next.onload=()=>{
   if(project.photo!==current)return;
   image=next;
   const canvas=$('studioPhotoCanvas');
   const ratio=Math.min(1,1000/Math.max(next.width,next.height));
   canvas.width=Math.max(1,Math.round(next.width*ratio));
   canvas.height=Math.max(1,Math.round(next.height*ratio));
   refresh();
  };
  next.src=current;
 }
 function jpg(canvas, size=760, quality=.72) {
  const target=document.createElement('canvas'), ratio=Math.min(1,size/Math.max(canvas.width,canvas.height));
  target.width=Math.max(1, Math.round(canvas.width*ratio));target.height=Math.max(1, Math.round(canvas.height*ratio));
  target.getContext('2d').drawImage(canvas,0,0,target.width,target.height);
  return target.toDataURL('image/jpeg',quality);
 }
 async function browsePhoto(file) {
  if(!file)return;
  const photo=await createImageBitmap(file);
  try{
   const canvas=document.createElement('canvas');
   const ratio=Math.min(1,1000/Math.max(photo.width,photo.height));
   canvas.width=Math.max(1,Math.round(photo.width*ratio));canvas.height=Math.max(1,Math.round(photo.height*ratio));
   canvas.getContext('2d').drawImage(photo,0,0,canvas.width,canvas.height);
   project.photo=jpg(canvas,1000,.77);project.corners=[];setPhoto();
  }finally{photo.close();}
 }
 function rows(kind) {
  const profile=kind==='parts', parent=$(profile?'studioProfiles':'studioGlass');
  parent.replaceChildren();
  project[kind].forEach((row,index)=>{
   const tr=el('tr',null,parent);
   for(const [name,label] of (profile?[
    ['code','Profil kodu'],['name','Profil adı'],['length','Kesim (mm)'],['qty','Adet'],['stock','Stok (mm)']
   ]:[['name','Cam tipi / işaret'],['width','Net en (mm)'],['height','Net boy (mm)'],['qty','Adet']])){
    const input=el('input',null,el('td',null,tr));
    input.setAttribute('aria-label',label+' '+(index+1));
    const shaped=!profile&&Array.isArray(row.outline)&&['width','height'].includes(name);
    input.value=shaped?'':row[name]??'';
    if(shaped){input.disabled=true;input.placeholder='Şekilli';}
    if(!['code','name'].includes(name)){input.type='number';input.min='0';input.step=name==='qty'?'1':'0.1';}
    input.oninput=()=>{row[name]=input.value;refresh();};
   }
   const remove=el('button','Kaldır',el('td',null,tr));remove.type='button';
   remove.onclick=()=>{project[kind].splice(index,1);rows(kind);refresh();};
  });
 }
 function renderState(){
  for(const [key,id] of Object.entries(fields))$(id).value=project[key]??'';
  for(const [key,id] of Object.entries(screenFields))$(id).value=project.screenSizing?.[key]??(key==='qty'?1:'');
  rows('parts');rows('glass');setPhoto();renderDrawingSource();renderPanelSetup();refresh();
 }
 function approvalState(){
  const state=project.approval;
  return state && state.fingerprint===fingerprint() ? state : null;
 }
 function fingerprint(){
  const {approval,...data}=project;
  return JSON.stringify(data);
 }
 function refresh(){
  const isRoof=roofs.has(project.system);
  $('studioDepthGroup').hidden=$('studioSupportsGroup').hidden=!isRoof;
  $('studioPanelLabel').textContent=isRoof?'Panel / lamel sayısı':'Kanat / bölüm sayısı';
  try{renderPreviews();$('studioMeasureStatus').textContent='';}
  catch(error){$('studioMeasureStatus').textContent=error.message;}
  const current=approvalState();
  $('studioApprovalResult').textContent=current ? ({
   pending:'Müşteri onayı bekleniyor.', approved:'Müşteri onayladı.', changes:'Müşteri değişiklik istedi.'
  }[current.status]||'Bağlantı hazır.') : project.approval ? 'Proje değişti. Bu sürüm için yeni müşteri bağlantısı oluşturun.' : 'Müşteriye göndermek için bu sürüme bağlantı oluşturun.';
  const link=$('studioApprovalLink');link.hidden=!current;link.value=current?.url||'';
  $('studioShare').disabled=$('studioCheck').disabled=!current;
  const screen=isScreen(project.system);
  $('studioGlass').closest('.studio-scroll').hidden=screen;
  $('studioGlassColor').closest('label').hidden=screen;
  $('studioAddGlass').hidden=$('studioGlassPdf').hidden=screen;
  $('studioScreenCut').hidden=!screen;
  $('studioScreenResult').textContent=screen&&validScreenMesh()
   ? 'Tül · '+fmt(project.screenMesh.width)+' × '+fmt(project.screenMesh.height)+' mm · '+project.screenMesh.qty+' adet' : '';
  $('studioMaterialHint').textContent=screen?'Kasa paylarını kullandığınız serinin imalat föyünden alın.'
   :'İmalat için çizimdeki net cam ve profil ölçülerini kontrol edin.';
 }
 async function save(){
  dims();
  if(!project.name.trim())throw Error('Proje / klasör adı girin.');
  if(window.ProfilX?.saveOperation) window.ProfilX.saveOperation('project',project.name,JSON.stringify(project));
  else {
   const prefix=await webProjectPrefix();
   localStorage.setItem(prefix+project.id,JSON.stringify(project));
   await savedProjects();
  }
  status('Proje kaydı oluşturuldu.');
 }
 async function webProjectPrefix(){
  if(!webOwner)webOwner=request('identity',{}).then(value=>value.owner).catch(error=>{webOwner=null;throw error;});
  return 'profilx.project.'+await webOwner+'.';
 }
 async function savedProjects(){
  if(window.ProfilX)return;
  const prefix=await webProjectPrefix(), select=$('studioSaved');
  select.replaceChildren();el('option','Kayıt seçin',select).value='';
  for(const key of Object.keys(localStorage).filter(key=>key.startsWith(prefix))){
   const saved=JSON.parse(localStorage.getItem(key));
   if(saved?.name)el('option',saved.name,select).value=key;
  }
  $('studioSavedLabel').hidden=select.options.length<2;
 }
 function open(state){
  const {approval:legacyApproval,...legacyFields}=state||{};
  const preserveApproval=(state?.glassColor===undefined||state?.panelSetup===undefined)
   && legacyApproval?.fingerprint===JSON.stringify(legacyFields);
  project={...defaults(),...(state||{})};
  if(!/^#[0-9a-f]{6}$/i.test(project.color))project.color='#3e4b53';
  project.id=typeof project.id==='string'&&/^[0-9a-f-]{36}$/.test(project.id)?project.id:newId();
  if(!systems[project.system])project.system='folding';
  if(!glazing[project.glassColor])project.glassColor='clear';
  if(state?.glassUnit===undefined&&(project.system==='tam'||/AB40T|ısıcam/i.test(project.series)))project.glassUnit='insulated';
  if(!project.panelSetup||Array.isArray(project.panelSetup))project.panelSetup={};
  if(!project.screenSizing||Array.isArray(project.screenSizing))project.screenSizing={};
  if(preserveApproval)project.approval={...legacyApproval,fingerprint:fingerprint()};
  leave();clearClip();resetMotion();selectedPane=0;
  drawAngle=-.52;
  setStep(0,false);
  renderState();
  status('');
  if(!window.ProfilX)savedProjects().catch(error=>status(error.message));
  drawingOptions().catch(error=>{$('studioDrawingStatus').textContent=error.message;});
 }
 function docRows(kind){
  if(!project[kind].length)throw Error(kind==='glass'?'En az bir net cam ölçüsü girin.':'En az bir profil kesim satırı girin.');
  const positive=(v,label,max=50000)=>number(v,label,.1,max);
  const qty=v=>number(v,'Adet',1,1000,true);
  if(kind==='glass'){
   return project.glass.map(row=>{
    if(!row.name.trim())throw Error('Cam tipi veya işareti girin.');
    if(Array.isArray(row.outline))return [row.name.trim(),'Şekilli','Şekilli',qty(row.qty),glassFinish().name];
    return [row.name.trim(),positive(row.width,'Net cam eni'),positive(row.height,'Net cam boyu'),qty(row.qty),glassFinish().name];
   });
  }
  return project.parts.map(row=>{
   if(!row.code.trim())throw Error('Profil kodu girin.');
   return [row.code.trim(),row.name.trim(),positive(row.length,'Kesim boyu'),qty(row.qty),positive(row.stock,'Stok boyu')];
  });
 }
 function optimize(rows){
  const kerf=number(project.kerf,'Testere payı',0,50), groups=new Map();
  let count=0;
  for(const [code,name,length,qty,stock] of rows){
   const key=JSON.stringify([code,stock]), work=groups.get(key)||{code,name,stock,parts:[]};
   count+=qty;
   if(count>3000)throw Error('Bir planda en fazla 3000 parça yerleştirilebilir.');
   if(length+kerf>stock+1e-7)throw Error(code+' kesimi stok boyuna sığmıyor.');
   for(let n=0;n<qty;n++)work.parts.push(length);
   groups.set(key,work);
  }
  const result=[];
  for(const {code,stock,parts} of groups.values()){
   parts.sort((a,b)=>b-a);
   const bars=[];
   for(const part of parts){
    let fit=null;
    const used=part+kerf;
    for(const bar of bars)if(bar.left+1e-7>=used&&(!fit||bar.left<fit.left))fit=bar;
    if(!fit){fit={left:stock,cuts:[]};bars.push(fit);}
    fit.cuts.push(part);fit.left-=used;
   }
   bars.forEach(({left,cuts},i)=>result.push([code,stock,i+1,cuts.map(fmt).join(' + '),fmt(Math.max(0,left))]));
  }
  return result;
 }
 function table(parent, headers, rows){
  const t=el('table',null,parent), head=el('tr',null,el('thead',null,t)), b=el('tbody',null,t);
  headers.forEach(h=>el('th',h,head));
  rows.forEach(row=>{const tr=el('tr',null,b);row.forEach(v=>el('td',typeof v==='number'?fmt(v):v,tr));});
 }
 async function print(type){
  dims();
  if(!project.name.trim())throw Error('Proje / klasör adı girin.');
  const titles={proposal:'ProfilX Montaj Önizlemesi',glass:'ProfilX Cam Siparişi',parts:'ProfilX İmalat ve Kesim Planı'};
  const root=$('studioPrint');root.replaceChildren();
  el('h1',titles[type],root);el('h2',project.name,root);
  if(project.customer.trim())el('p','Müşteri · '+project.customer,root);
  el('p',systems[project.system]+(project.series?' · '+project.series:'')+' · '+fmt(Number(project.width))+' × '+fmt(Number(project.height))+' mm',root);
  if(roofs.has(project.system))el('p','Açılım derinliği '+fmt(Number(project.depth))+' mm · '+project.supports+' modül',root);
  if(!isScreen(project.system))el('p','Cam rengi · '+glassFinish().name+' · '+(project.glassUnit==='insulated'?'Isıcam':'Tek cam'),root);
  drawFrameTable(root);
  const panelList=ProfilXMontage.panels(project,dims());
  if(panelList.length)table(root,['Panel','Hareket','Jaluzi'],
   panelList.map(panel=>[panel.label,ProfilXMontage.labels[panel.motion],panel.blind?'Isıcam içi jaluzi':'—']));
  if(type==='proposal'){
   const shot=el('img',null,root);
   shot.alt='Montaj önizlemesi';shot.src=jpg(image&&project.corners.length===4?$('studioPhotoCanvas'):$('studioModel'));
   if(shot.decode)await shot.decode();
   el('p','Bu görünüş ölçüye bağlı montaj önizlemesidir.',root);
  }else{
   if(isScreen(project.system)&&project.screenMesh&&!validScreenMesh())
    throw Error('Sineklik ölçüleri veya payları değişti. Kasa ve tül hesabını yeniden yapın.');
   const data=docRows(type);
   el('p','Ölçü kaynağı · '+(project.source||'Elle girilen net ölçüler'),root);
   const approved=approvalState();
   el('p',approved?.status==='approved'?'Müşteri onayı · '+new Date(approved.decidedAt*1000).toLocaleString('tr-TR'):'Müşteri onayı · Bu sürüm için kayıt yok',root);
   if(type==='glass')glassTable(root,data);
   else{
    const plan=optimize(data);
    table(root,['Profil kodu','Profil','Kesim (mm)','Adet','Stok (mm)'],data);
    el('h2','Profil bazında stok yerleşimi',root);
    el('p','Testere payı '+fmt(Number(project.kerf))+' mm / kesim',root);
    table(root,['Profil kodu','Stok (mm)','Çubuk','Kesim sırası (mm)','Kalan (mm)'],plan);
    if(isScreen(project.system)&&project.screenMesh){
     if(!validScreenMesh())throw Error('Sineklik ölçüleri veya payları değişti. Kasa ve tül hesabını yeniden yapın.');
     el('h2','Tül ölçüsü',root);
     table(root,['Net en (mm)','Net boy (mm)','Adet'],[[project.screenMesh.width,project.screenMesh.height,project.screenMesh.qty]]);
    }
    if(!isScreen(project.system)&&project.glass.length){
     el('h2','Cam siparişi',root);
     glassTable(root,docRows('glass'));
    }
   }
  }
  if(window.ProfilX?.saveOperation)window.ProfilX.saveOperation('project',project.name,JSON.stringify(project));
  document.body.classList.add('studio-print');
  if(window.ProfilX)window.ProfilX.print(titles[type]);else window.print();
 }
 function request(action, data) {
  if(!window.ProfilX?.projectRequest){
   return fetch('/api/project-share',{method:'POST',credentials:'same-origin',
    headers:{'Content-Type':'application/json'},body:JSON.stringify({action,...data})})
    .then(async response=>{if(!response.ok)throw Error(await failure(response.status));return response.json();});
  }
  return new Promise((resolve,reject)=>{
   const id=String(++requestId);
   const timer=setTimeout(()=>{requests.delete(id);reject(Error('Sunucudan yanıt alınamadı.'));},90000);
   requests.set(id,(value, error)=>{clearTimeout(timer);if(error)reject(Error(error));else resolve(value);});
   window.ProfilX.projectRequest(id,JSON.stringify({action,...data}));
  });
 }
 function failure(code) {
  return ({401:'ProfilX hesabınızla giriş yapın.',403:'Hesap doğrulanamadı.',404:'Bağlantı bulunamadı veya süresi doldu.',
   413:'Önizleme dosyası çok büyük.',429:'Çok sık bağlantı oluşturuldu. Bir süre sonra tekrar deneyin.',
   507:'Aktif bağlantı kotası doldu.'})[code]||'Proje bağlantısı hazırlanamadı.';
 }
 function response(id,value,error){
  const callback=requests.get(id);
  if(callback){requests.delete(id);callback(value,error);}
 }
 async function publish(){
  dims();
  if(!project.name.trim())throw Error('Proje / klasör adı girin.');
  const key=fingerprint(), dateProject=project;
  renderPreviews(true);
  const preview=jpg($('studioUsePhoto').checked&&image&&project.corners.length===4?$('studioPhotoCanvas'):$('studioModel'),700,.72).split(',')[1];
  const result=await request('publish',{
   title:project.name.trim(), system:systems[project.system], width:Number(project.width),
   height:Number(project.height),depth:roofs.has(project.system)?Number(project.depth):null,preview
  });
  if(project!==dateProject||fingerprint()!==key){await request('revoke',{token:result.token});throw Error('Proje değişti. Bağlantıyı tekrar oluşturun.');}
  // Keep the content fingerprint separate from the mutable approval status.
  project.approval={...result,fingerprint:key};
  await save();refresh();status('Müşteri bağlantısı hazır.');
 }
 async function check(){
  const current=approvalState();
  if(!current)return;
  const result=await request('status',{token:current.token});
  if(approvalState()!==current)return;
  project.approval={...current,...result};
  await save();refresh();
 }
 async function revoke(){
  if(!project.approval)return;
  await request('revoke',{token:project.approval.token});
  project.approval=null;await save();refresh();status('Müşteri bağlantısı kapatıldı.');
 }
 function share(){
  const item=approvalState();
  if(!item)return;
  if(window.ProfilX?.shareStudioLink)window.ProfilX.shareStudioLink(item.url);
  else if(navigator.share)navigator.share({title:project.name,url:item.url}).catch(()=>{});
  else if(navigator.clipboard)navigator.clipboard.writeText(item.url).then(()=>status('Bağlantı kopyalandı.'));
  else $('studioApprovalLink').select();
 }
 function glb(){
  const {w,d}=dims(), floats=[], primitives=[], bufferViews=[], accessors=[];
  for(const material of [0,1,2,3]){
   const start=floats.length, mins=[Infinity,Infinity,Infinity], maxes=[-Infinity,-Infinity,-Infinity];
   for(const box of boxes().filter(item=>item.material===material)){
    const points=vertices(box).map(([x,y,z])=>[x-w/2,y,z-d/2]);
    for(const [a,b,c,d] of faces)for(const i of [a,b,c,a,c,d]){
     const point=points[i];
     for(let j=0;j<3;j++){mins[j]=Math.min(mins[j],point[j]);maxes[j]=Math.max(maxes[j],point[j]);}
     floats.push(...point);
    }
   }
   if(floats.length===start)continue;
   const view=bufferViews.push({buffer:0,byteOffset:start*4,byteLength:(floats.length-start)*4,target:34962})-1;
   const accessor=accessors.push({bufferView:view,componentType:5126,count:(floats.length-start)/3,type:'VEC3',min:mins,max:maxes})-1;
   primitives.push({attributes:{POSITION:accessor},material});
  }
  const rgba=[1,3,5].map(i=>parseInt(project.color.slice(i,i+2),16)/255).concat(1);
  const material=(base,alpha)=>({doubleSided:true,alphaMode:alpha,pbrMetallicRoughness:{baseColorFactor:base,metallicFactor:0,roughnessFactor:.6}});
  const finish=glassFinish();
  const config={asset:{version:'2.0'},scene:0,scenes:[{nodes:[0]}],nodes:[{mesh:0}],
   meshes:[{primitives}],materials:[material(rgba,'OPAQUE'),material([...finish.rgb,finish.alpha],'BLEND'),
    material([.89,.88,.83,1],'OPAQUE'),material([.36,.42,.41,.63],'BLEND')],
   buffers:[{byteLength:floats.length*4}],bufferViews,accessors};
  const json=new TextEncoder().encode(JSON.stringify(config)), jsonBytes=(json.length+3)&~3;
  const length=28+jsonBytes+floats.length*4, out=new Uint8Array(length), data=new DataView(out.buffer);
  for(const [offset,value] of [[0,0x46546c67],[4,2],[8,length],[12,jsonBytes],[16,0x4e4f534a],[20+jsonBytes,floats.length*4],[24+jsonBytes,0x004e4942]])
   data.setUint32(offset,value,true);
  out.fill(32,20,20+jsonBytes);out.set(json,20);
  floats.forEach((n,i)=>data.setFloat32(28+jsonBytes+i*4,n,true));
  let encoded='';for(let i=0;i<out.length;i+=8192)encoded+=String.fromCharCode(...out.subarray(i,i+8192));
  return btoa(encoded);
 }
 async function ar(){
  if(!window.ProfilX?.openStudioAr)throw Error('Canlı AR için ProfilX Android’i açın.');
  const result=await request('model',{model:glb()});
  window.ProfilX.openStudioAr(result.url);
  status('Model kamera görünümüne gönderildi.');
 }
 function glassTable(parent,data){
  table(parent,['Cam tipi / işaret','Net en (mm)','Net boy (mm)','Adet','Cam rengi'],data);
  for(const row of project.glass.filter(item=>Array.isArray(item.outline))){
   el('h3',row.name,parent);
   table(parent,['Köşe (saat yönünde)','X (mm)','Y (mm)'],row.outline.map(([x,y],index)=>['ABCD'[index],x,y]));
  }
 }
 function drawFrameTable(parent){
  if(!project.frames?.length)return;
  table(parent,['Kasa','Dış en (mm)','Sol boy (mm)','Sağ boy (mm)','Dönüş (°)'],
   project.frames.map(frame=>[frame.name,frame.width,frame.height,frame.rightHeight,frame.turn]));
 }
 function renderDrawingSource(){
  const linked=Boolean(project.drawingName);
  for(const key of ['system','series','width','height','depth','panels','supports','layoutRows']){
   const field=$(fields[key]);
   if(field.tagName==='SELECT')field.disabled=linked;
   else field.readOnly=linked;
  }
  $('studioUnlinkDrawing').hidden=!linked;
  $('studioDrawingStatus').textContent=linked
   ? 'Çizim: '+project.drawingName+(project.frames?.length>1?' · 3B görünüş ilk kasayı gösterir.':'')
    +(project.drawingWarning?' · '+project.drawingWarning:'')
   : 'Çizimi seçip ölçüleri, net cam listesini ve profil kesimlerini aktarabilirsiniz.';
  const measurements=$('studioDrawingMeasures');measurements.replaceChildren();drawFrameTable(measurements);
 }
 function nativeDrawing(method,args=[]){
  return new Promise((resolve,reject)=>{
   const id=String(++requestId);
   const timer=setTimeout(()=>{requests.delete(id);reject(Error('Çizim isteği zaman aşımına uğradı.'));},180000);
   requests.set(id,(value,error)=>{clearTimeout(timer);if(error)reject(Error(error));else resolve(value);});
   window.ProfilX[method](id,...args);
  });
 }
 async function saveWebDrawing(type,drawing){
  const name=drawing.title?.trim();
  if(!name)throw Error('Kayıtlı çizim için proje adı girin.');
  const prefix=await webProjectPrefix();
  localStorage.setItem(prefix+'drawing:'+encodeURIComponent(type+'|'+name),
   JSON.stringify({kind:type,name,snapshot:drawing}));
  const status=$('workshopStatus');status.hidden=false;status.textContent='Çizim kaydedildi. Projeler ve montaj bölümünden seçebilirsiniz.';
 }
 async function drawingOptions(){
  const select=$('studioDrawing'),selected=select.value;
  const options=[];
  if(window.ProfilX?.studioDrawingOptions)options.push(...await nativeDrawing('studioDrawingOptions'));
  else if(!window.ProfilX){
   const prefix=(await webProjectPrefix())+'drawing:';
   for(const id of Object.keys(localStorage).filter(key=>key.startsWith(prefix))){
    const stored=JSON.parse(localStorage.getItem(id));
    if(stored?.name)options.push({id,name:stored.name,detail:'Kayıtlı çizim'});
   }
   for(const [mode,label] of [['balcony','Cam balkon'],['pvc','PVC'],['thermal','Isı yalıtımlı doğrama']]){
    if(localStorage.getItem('profilx-workshop-'+mode))
     options.push({id:'draft:'+mode,name:label,detail:'Bu tarayıcıdaki son taslak'});
   }
  }
  select.replaceChildren();
  el('option',options.length?'Çizim seçin':'Kayıtlı çizim bulunamadı',select).value='';
  for(const option of options)el('option',option.name+' · '+option.detail,select).value=option.id;
  if(options.some(option=>option.id===selected))select.value=selected;
  $('studioImportDrawing').disabled=!options.length;
 }
 function drawingData(record){
  if(!record.drawingMode)return record;
  const {drawingMode,snapshot,name}=record;
  if(drawingMode!=='draw')return Workshop.projectDrawing(drawingMode,snapshot,name);
  const fields=snapshot.fields||{};
  return {name,system:'composite',drawingName:name,width:Number(fields.drawW),height:Number(fields.drawH),
   panels:1,parts:[],glass:[],source:name,drawingWarning:'Kompozit çiziminde cam siparişi ölçüsü bulunmuyor.'};
 }
 async function importDrawing(){
  const id=$('studioDrawing').value;
  if(!id)throw Error('Aktarılacak kayıtlı çizimi seçin.');
  if((project.parts.length||project.glass.length)&&!window.confirm('Bu projedeki mevcut profil ve cam listeleri seçilen çizimin listeleriyle değiştirilsin mi?'))return;
  const active=project;
  let record;
  if(window.ProfilX?.studioDrawingImport)record=await nativeDrawing('studioDrawingImport',[id]);
  else if(id.startsWith('draft:')){
   const mode=id.slice(6);
   const snapshot=JSON.parse(localStorage.getItem('profilx-workshop-'+mode)||'null');
   if(!snapshot)throw Error('Çizim taslağı bulunamadı.');
   record={drawingMode:mode,snapshot,name:snapshot.title};
  }else{
   const prefix=(await webProjectPrefix())+'drawing:';
   if(!id.startsWith(prefix))throw Error('Çizim hesabınızda bulunamadı.');
   const stored=JSON.parse(localStorage.getItem(id)||'null');
   if(!stored)throw Error('Kayıtlı çizim bulunamadı.');
   record={drawingMode:stored.kind,snapshot:stored.snapshot,name:stored.name};
  }
  if(project!==active)return;
  const data=drawingData(record);
  number(data.width,'Çizim eni',100,100000);
  number(data.height,'Çizim boyu',100,100000);
  const keep={id:project.id,name:project.name.trim()||data.name,customer:project.customer.trim()||data.customer||'',
   glassColor:project.glassColor,photo:project.photo,corners:[],approval:project.approval};
  project={...project,...data,...keep,frames:data.frames||[],parts:data.parts||[],glass:data.glass||[],
   drawingName:data.drawingName||data.name,drawingWarning:data.drawingWarning||'',panelSetup:{},
   layoutRows:data.frames?.[0]?.rows||1,glassUnit:(data.system==='tam'||/AB40T|ısıcam/i.test(data.series||''))?'insulated':project.glassUnit};
  project.screenMesh=null;
  resetMotion();
  renderState();dims();
  status(project.glass.length?'Çizim ölçüleri ve '+project.glass.length+' cam satırı aktarıldı.':'Çizim ölçüleri aktarıldı.');
 }
 function panels(){return ProfilXMontage.panels(project,dims());}
 function resetMotion(){
  if(motionFrame)cancelAnimationFrame(motionFrame);
  motionFrame=0;motion={open:{},blind:{},tilt:{}};
 }
 function setStep(step,validate=true){
  if(validate&&step>0)dims();
  if(studioStep===2&&step!==2)leave();
  studioStep=step;
  for(const page of document.querySelectorAll('[data-studio-page]'))page.hidden=Number(page.dataset.studioPage)!==step;
  for(const button of document.querySelectorAll('[data-studio-step]')){
   if(Number(button.dataset.studioStep)===step)button.setAttribute('aria-current','step');
   else button.removeAttribute('aria-current');
  }
  $('studioPrevious').hidden=step===0;$('studioNext').hidden=step===4;
  if(step===1)renderPanelSetup();
  if(step===2){renderPanelControls();renderPreviews();}
 }
 function renderPanelSetup(){
  const layout=$('studioPanelLayout'),editor=$('studioPanelEditors');
  layout.replaceChildren();editor.replaceChildren();
  $('studioRowsGroup').hidden=isVertical()||roofs.has(project.system);
  $('studioGlassUnit').disabled=isScreen(project.system)||['pergola','bio','composite'].includes(project.system);
  $('studioAllBlinds').disabled=!ProfilXMontage.supportsBlind(project);
  let items;
  try{items=panels();}catch(error){$('studioPanelSummary').textContent=error.message;return;}
  const active=items.filter(item=>item.motion!=='fixed').length,blinds=items.filter(item=>item.blind).length;
  $('studioPanelSummary').textContent=items.length+' panel · '+active+' hareketli · '+(items.length-active)+' sabit · '+blinds+' jaluzili';
  layout.style.setProperty('--studio-columns',Math.min(items[0]?.columns||1,8));
  if(!items.some(item=>item.id===selectedPane))selectedPane=items[0]?.id||0;
  for(const panel of items){
   const cell=el('button','P'+panel.id+' · '+ProfilXMontage.labels[panel.motion]+(panel.blind?' · Jaluzi':''),layout);
   cell.type='button';cell.title=panel.label;cell.setAttribute('aria-pressed',String(selectedPane===panel.id));
   cell.onclick=()=>{selectedPane=panel.id;renderPanelSetup();};
   if(panel.id!==selectedPane)continue;
   const card=el('div',null,editor);card.className='studio-panel-card';
   el('strong',panel.label,card);
   const select=el('select',null,el('label','Hareket biçimi ',card));
   for(const key of ProfilXMontage.options(project.system))el('option',ProfilXMontage.labels[key],select).value=key;
   select.value=panel.motion;
   select.onchange=()=>changePanel(panel.id,select.value,panel.blind);
   const label=el('label',null,card), input=el('input',null,label);
   input.type='checkbox';input.checked=panel.blind;input.disabled=!ProfilXMontage.supportsBlind(project);
   label.append(' Isıcam içi jaluzi');
   input.onchange=()=>changePanel(panel.id,panel.motion,input.checked);
  }
 }
 function changePanel(id,kind,blind){
  project.panelSetup={...project.panelSetup,[id]:{motion:kind,blind}};
  resetMotion();renderPanelSetup();renderPanelControls();
 }
 function setEveryPanel(change){
  const setup={};
  for(const panel of panels())setup[panel.id]=change(panel);
  project.panelSetup=setup;
  resetMotion();renderPanelSetup();renderPanelControls();
 }
 function renderPanelControls(){
  const target=$('studioPanelControls');target.replaceChildren();
  let items;
  try{items=panels();}catch(error){return;}
  for(const panel of items){
   if(panel.motion!=='fixed'){
    const button=el('button','P'+panel.id+' '+((motion.open[panel.id]??0)>.5?'kapat':'aç'),target);
    button.type='button';button.title=panel.label;
    button.onclick=()=>perform(()=>togglePanel(panel.id));
   }
   if(panel.blind){
    const button=el('button','P'+panel.id+((motion.blind[panel.id]??1)>.55?' jaluzisini kaldır':' jaluzisini indir'),target);
    button.type='button';button.onclick=()=>perform(()=>setBlind([panel.id]));
    const tilt=el('button','P'+panel.id+' çıtalarını çevir',target);
    tilt.type='button';tilt.onclick=()=>perform(()=>setBlind([panel.id],true));
   }
  }
 }
 function renderPreviews(force=false){
  if(!force&&studioStep!==2)return;
  renderModel($('studioModel'));
  renderPhoto();
  if(liveStream)renderModel($('studioLiveOverlay'),motion,{
   transparent:true,scale:Number($('studioLiveScale').value),offset:cameraOffset
  });
 }
 const ease=value=>value*value*(3-2*value);
 function animate(duration,next,done){
  if(motionFrame)cancelAnimationFrame(motionFrame);
  let start;
  const tick=now=>{
   if(start===undefined)start=now;
   const amount=Math.min(1,(now-start)/duration);
   next(amount);
   renderPreviews();
   if(amount<1)motionFrame=requestAnimationFrame(tick);
   else{motionFrame=0;renderPanelControls();if(done)done();}
  };
  motionFrame=requestAnimationFrame(tick);
 }
 function checkClip(){
  if(clipJob)throw Error('Video oluşturulurken panel ayarı değiştirilemez.');
 }
 function movePanels(ids,to){
  checkClip();
  const start=ids.map(id=>motion.open[id]||0);
  animate(760,t=>ids.forEach((id,i)=>{motion.open[id]=start[i]+(to-start[i])*ease(t);}));
 }
 function togglePanel(id) {
  const panel=panels().find(item=>item.id===id);
  if(!panel)return;
  if(panel.motion==='fixed'){
   $('studioMeasureStatus').textContent='P'+id+' sabit panel.';
   return;
  }
  movePanels([id],(motion.open[id]||0)>.5?0:1);
 }
 function setBlind(ids,tilt=false){
  checkClip();
  if(!ids.length)throw Error('Önce ısıcam içi jaluzi ekleyin.');
  const state=tilt?motion.tilt:motion.blind,defaultValue=tilt?0:1;
  const start=ids.map(id=>state[id]??defaultValue);
  const target=start.some(value=>value>.55)?0:1;
  animate(630,t=>ids.forEach((id,i)=>{state[id]=start[i]+(target-start[i])*ease(t);}));
 }
 function cycleState(t,items){
  const fraction=t<.37?ease(t/.37):t<.57?1:1-ease((t-.57)/.43);
  for(const panel of items){
   motion.open[panel.id]=panel.motion==='fixed'?0:fraction;
   if(panel.blind){motion.blind[panel.id]=1-.84*fraction;motion.tilt[panel.id]=fraction;}
  }
 }
 function playCycle(){
  checkClip();
  const items=panels();
  if(!items.some(item=>item.motion!=='fixed'||item.blind))throw Error('Önce hareketli panel veya jaluzi tanımlayın.');
  animate(4400,t=>cycleState(t,items));
 }
 function perform(fn){
  try{fn();}catch(error){status(error.message);}
 }
 async function startLiveCamera(){
  if(liveStream)return;
  if(!navigator.mediaDevices?.getUserMedia)throw Error('Bu ortamda canlı kamera açılamıyor. Güncel Android WebView veya HTTPS tarayıcı kullanın.');
  const ticket=++liveTicket,notice=$('studioCameraStatus');
  notice.textContent='Kamera izni bekleniyor…';
  try{
   const stream=await navigator.mediaDevices.getUserMedia({
    video:{facingMode:{ideal:'environment'},width:{ideal:1280},height:{ideal:720}},audio:false
   });
   if(ticket!==liveTicket||studioStep!==2){stream.getTracks().forEach(track=>track.stop());return;}
   liveStream=stream;
   const video=$('studioLiveVideo');
   video.srcObject=stream;
   await video.play();
   if(ticket!==liveTicket)return;
   $('studioLiveStage').hidden=$('studioLiveStop').hidden=$('studioLiveScaleGroup').hidden=false;
   $('studioLiveStart').hidden=true;cameraOffset=[0,0];
   for(const track of stream.getTracks())track.onended=()=>{
    if(liveStream===stream){stopLiveCamera();notice.textContent='Kamera bağlantısı kesildi. Yeniden açmayı deneyin.';}
   };
   notice.textContent='Canlı kamera açık. Modeli sürükleyin ve boyutunu ayarlayın.';
   renderPreviews();
  }catch(error){
   if(ticket!==liveTicket)return;
   stopLiveCamera();
   const messages={NotAllowedError:'Kamera izni verilmedi. Uygulama ayarlarından kamera iznini açın.',
    NotFoundError:'Bu cihazda kullanılabilir kamera bulunamadı.',
    NotReadableError:'Kamera başka bir uygulamada kullanılıyor olabilir. Kamerayı kapatıp tekrar deneyin.',
    OverconstrainedError:'Kamera bu önizleme biçimini desteklemiyor.'};
   notice.textContent=messages[error.name]||'Kamera açılamadı. Galeriden montaj fotoğrafı da seçebilirsiniz.';
  }
 }
 function stopLiveCamera(){
  liveTicket++;
  const stream=liveStream;liveStream=null;
  if(stream)for(const track of stream.getTracks()){track.onended=null;track.stop();}
  $('studioLiveVideo').srcObject=null;
  $('studioLiveStage').hidden=$('studioLiveStop').hidden=$('studioLiveScaleGroup').hidden=true;
  $('studioLiveStart').hidden=false;
  $('studioCameraStatus').textContent='';
 }
 function readyClip(){
  if(clipJob&&clipJob.recorder.state!=='inactive')clipJob.recorder.stop();
 }
 function leave(){
  readyClip();
  if(motionFrame)cancelAnimationFrame(motionFrame);
  motionFrame=0;
  stopLiveCamera();
 }
 function clearClip(){
  if(clipUrl)URL.revokeObjectURL(clipUrl);
  clipUrl='';clipBlob=null;
  $('studioSaveClip').hidden=true;
  const video=$('studioClip');video.removeAttribute('src');video.load();video.hidden=true;
  const link=$('studioClipDownload');link.hidden=true;link.removeAttribute('href');
  $('studioClipStatus').textContent='';
 }
 function recordClip(){
  checkClip();
  const items=panels(),selection=$('studioClipMode').value;
  if(!items.some(item=>item.motion!=='fixed'||item.blind))throw Error('Önce hareketli panel veya jaluzi tanımlayın.');
  if(selection==='photo'&&(!image||project.corners.length!==4))throw Error('Montaj fotoğrafını seçip dört köşeyi işaretleyin.');
  if(selection==='camera'&&!liveStream)throw Error('Video oluşturmak için önce canlı kamerayı açın.');
  if(typeof MediaRecorder==='undefined'||!HTMLCanvasElement.prototype.captureStream)
   throw Error('Bu cihazda video üretimi desteklenmiyor. Aç / kapa animasyonunu ekranda oynatabilirsiniz.');
  const mimeType=['video/webm;codecs=vp8','video/webm','video/mp4'].find(type=>MediaRecorder.isTypeSupported(type));
  if(!mimeType)throw Error('Cihaz uygun video biçimini desteklemiyor. Animasyonu ekrandan oynatabilirsiniz.');
  const canvas=document.createElement('canvas');canvas.width=760;canvas.height=460;
  const context=canvas.getContext('2d');
  function draw(){
   if(selection==='photo'){drawPhotoInto(canvas,motion,false);return;}
   if(selection==='camera'){
    const video=$('studioLiveVideo'),r=Math.max(canvas.width/video.videoWidth,canvas.height/video.videoHeight);
    context.fillStyle='#0d2531';context.fillRect(0,0,canvas.width,canvas.height);
    if(video.videoWidth&&video.videoHeight)
     context.drawImage(video,(canvas.width-video.videoWidth*r)/2,(canvas.height-video.videoHeight*r)/2,video.videoWidth*r,video.videoHeight*r);
    renderModel(overlayBuffer,motion,{transparent:true,scale:Number($('studioLiveScale').value),offset:cameraOffset});
    context.drawImage(overlayBuffer,0,0,canvas.width,canvas.height);
    return;
   }
   renderModel(canvas);
  }
  cycleState(0,items);draw();
  const stream=canvas.captureStream(24);
  let recorder;
  try{recorder=new MediaRecorder(stream,{mimeType,videoBitsPerSecond:2400000});}
  catch(error){stream.getTracks().forEach(track=>track.stop());throw Error('Video kaydedici başlatılamadı.');}
  const chunks=[], owner=project, job={recorder};
  clipJob=job;
  clearClip();
  const button=$('studioRecordClip');
  $('studioClipStatus').textContent='Video oluşturuluyor…';
  recorder.ondataavailable=event=>{if(event.data?.size)chunks.push(event.data);};
  function finish(failed){
   stream.getTracks().forEach(track=>track.stop());
   if(clipJob===job)clipJob=null;
   if(project!==owner)return;
   button.disabled=false;
   if(failed||!chunks.length){$('studioClipStatus').textContent='Video oluşturulamadı. Animasyonu ekranda oynatabilirsiniz.';return;}
   const blob=new Blob(chunks,{type:mimeType.split(';')[0]});
   clipBlob=blob;clipUrl=URL.createObjectURL(blob);
   $('studioSaveClip').hidden=!window.ProfilX?.saveStudioClip;
   const video=$('studioClip');video.src=clipUrl;video.hidden=false;
   const link=$('studioClipDownload');link.href=clipUrl;link.download='ProfilX-montaj.'+(mimeType.includes('mp4')?'mp4':'webm');
   link.hidden=Boolean(window.ProfilX);
   $('studioClipStatus').textContent='Video hazır. Aşağıdaki oynatıcıdan izleyin.';
  }
  recorder.onerror=()=>{recorder.onstop=null;finish(true);};
  recorder.onstop=()=>finish(false);
  try{recorder.start();}catch(error){finish(true);return;}
  button.disabled=true;
  animate(4500,t=>{cycleState(t,items);draw();},readyClip);
 }
 async function saveClipFile(){
  if(!clipBlob||!window.ProfilX?.saveStudioClip)throw Error('Önce videoyu oluşturun.');
  const data=await new Promise((resolve,reject)=>{
   const reader=new FileReader();
   reader.onload=()=>resolve(String(reader.result).split(',')[1]);
   reader.onerror=()=>reject(Error('Video dosyası okunamadı.'));
   reader.readAsDataURL(clipBlob);
  });
  window.ProfilX.saveStudioClip(clipBlob.type,data);
 }
 function screenKey(){return JSON.stringify([project.system,project.width,project.height,project.screenSizing]);}
 function validScreenMesh(){return project.screenMesh?.key===screenKey();}
 function calculateScreen(){
  if(!isScreen(project.system))return;
  const {w,h}=dims(), fields=project.screenSizing;
  const codeX=String(fields.xCode||'').trim(),codeY=String(fields.yCode||'').trim();
  if(!codeX||!codeY)throw Error('Yatay ve dikey kasa profil kodunu girin.');
  const pay=(value,label)=>number(value,label,-300,1000);
  const cut=(outer,deduction,label)=>number(Math.round((outer-deduction)*100)/100,label,.1,50000);
  const width=w*1000,height=h*1000;
  const along=cut(width,pay(fields.xPay,'Yatay toplam pay'),'Yatay kasa kesimi');
  const upright=cut(height,pay(fields.yPay,'Dikey toplam pay'),'Dikey kasa kesimi');
  const meshW=cut(width,pay(fields.meshX,'Tül en payı'),'Tül eni'),meshH=cut(height,pay(fields.meshY,'Tül boy payı'),'Tül boyu');
  const stock=number(fields.stock,'Profil stok boyu',100,50000);
  const qty=number(fields.qty??1,'Sineklik adedi',1,500,true);
  if(project.parts.some(row=>row.screenPart)&&!window.confirm('Önceki kasa hesabı yeni ölçülerle güncellensin mi?'))return;
  project.parts=project.parts.filter(row=>!row.screenPart).concat([
   {code:codeX,name:'Yatay sineklik kasası',length:along,qty:qty*2,stock,screenPart:true},
   {code:codeY,name:'Dikey sineklik kasası',length:upright,qty:qty*2,stock,screenPart:true}
  ]);
  project.screenMesh={width:meshW,height:meshH,qty,key:screenKey()};
  rows('parts');
  status('Sineklik kasa kesimleri ve tül ölçüsü hesaplandı.');
 }
 function init(){
  const select=$('studioSystem');
  const groups=[
   ['Cam ve balkon',['folding','sliding','guillotine','tam','wind']],
   ['Çatı ve gölgeleme',['pergola','glassRoof','bio']],
   ['Doğrama',['aldox','c60','pvc','thermal']],
   ['Sineklik',['screenFixed','screenSlide','screenHinged','screenPleated','screenRoll']],
   ['Kaplama',['composite']]
  ];
  for(const [name,keys] of groups){
   const group=el('optgroup',null,select);group.label=name;
   for(const key of keys)el('option',systems[key],group).value=key;
  }
  for(const [value,finish] of Object.entries(glazing))el('option',finish.name,$('studioGlassColor')).value=value;
  for(const [key,id] of Object.entries(fields))$(id).oninput=()=>{
   const value=$(id).value;
   if(key==='system'&&project.system!==value){
    if((project.parts.length||project.glass.length||project.screenMesh)
      &&!window.confirm('Sistem değişince bu projedeki imalat satırları temizlenecek. Devam edilsin mi?')){
     $(id).value=project.system;return;
    }
    project.panelSetup={};project.parts=[];project.glass=[];project.screenSizing={};project.screenMesh=null;
    project.source='';selectedPane=0;resetMotion();
    if(isScreen(value)){project.panels=1;project.layoutRows=1;}
    project[key]=value;renderState();return;
   }
   project[key]=value;
   if(studioStep===1)renderPanelSetup();
   refresh();
  };
  const action=(id,fn)=>{$(id).onclick=async()=>{
   const button=$(id);button.disabled=true;
   try{await fn();}catch(error){status(error.message);}finally{button.disabled=false;refresh();}
  };};
  for(const button of document.querySelectorAll('[data-studio-step]'))
   button.onclick=()=>perform(()=>setStep(Number(button.dataset.studioStep)));
  action('studioPrevious',()=>setStep(studioStep-1));
  action('studioNext',()=>setStep(studioStep+1));
  action('studioAllFixed',()=>setEveryPanel(()=>({motion:'fixed',blind:false})));
  action('studioResetPanels',()=>{project.panelSetup={};resetMotion();renderPanelSetup();});
  action('studioAllBlinds',()=>setEveryPanel(panel=>({motion:panel.motion,blind:true})));
  action('studioLiveStart',startLiveCamera);
  action('studioLiveStop',()=>{if(clipJob&&$('studioClipMode').value==='camera')readyClip();stopLiveCamera();});
  action('studioOpenAll',()=>movePanels(panels().filter(panel=>panel.motion!=='fixed').map(panel=>panel.id),1));
  action('studioCloseAll',()=>movePanels(panels().filter(panel=>panel.motion!=='fixed').map(panel=>panel.id),0));
  action('studioPlayMotion',playCycle);
  action('studioBlindMotion',()=>setBlind(panels().filter(panel=>panel.blind).map(panel=>panel.id)));
  action('studioBlindTilt',()=>setBlind(panels().filter(panel=>panel.blind).map(panel=>panel.id),true));
  $('studioRecordClip').onclick=()=>perform(recordClip);
  action('studioSaveClip',saveClipFile);
  action('studioScreenCalculate',calculateScreen);
  for(const [key,id] of Object.entries(screenFields))$(id).oninput=()=>{project.screenSizing[key]=$(id).value;refresh();};
  const live=$('studioLiveOverlay');
  live.onpointerdown=event=>{cameraDrag=[event.clientX,event.clientY];live.setPointerCapture(event.pointerId);};
  live.onpointermove=event=>{
   if(!cameraDrag)return;
   const clamp=value=>Math.max(-.45,Math.min(.45,value));
   cameraOffset=[clamp(cameraOffset[0]+(event.clientX-cameraDrag[0])/live.clientWidth),clamp(cameraOffset[1]+(event.clientY-cameraDrag[1])/live.clientHeight)];
   cameraDrag=[event.clientX,event.clientY];renderPreviews();
  };
  live.onpointerup=live.onpointercancel=()=>{cameraDrag=null;};
  $('studioLiveScale').oninput=()=>renderPreviews();
  document.addEventListener('visibilitychange',()=>{if(document.hidden&&(liveStream||clipJob))leave();});
  action('studioSave',save);
  $('studioDrawing').onfocus=()=>drawingOptions().catch(error=>{$('studioDrawingStatus').textContent=error.message;});
  action('studioImportDrawing',importDrawing);
  action('studioUnlinkDrawing',()=>{
   if(!project.drawingName||!window.confirm('Bu projedeki aktarılan ölçüler ve listeler temizlensin mi?'))return;
   project.drawingName='';project.source='';project.drawingWarning='';project.frames=[];
   project.parts=[];project.glass=[];
   renderState();
  });
  $('studioSaved').onchange=async()=>{
   try{
    const key=$('studioSaved').value;
    if(key.startsWith(await webProjectPrefix()))open(JSON.parse(localStorage.getItem(key)));
   }catch(error){status(error.message);}
  };
  action('studioNew',()=>{if(window.confirm('Yeni proje açılsın mı?'))open(null);});
  action('studioPhoto',()=>{
   if(window.ProfilX?.pickStudioPhoto)window.ProfilX.pickStudioPhoto();
   else{$('studioFile').removeAttribute('capture');$('studioFile').click();}
  });
  action('studioCamera',()=>{
   if(window.ProfilX?.captureStudioPhoto)window.ProfilX.captureStudioPhoto();
   else{$('studioFile').setAttribute('capture','environment');$('studioFile').click();}
  });
  $('studioFile').onchange=()=>browsePhoto($('studioFile').files?.[0]).catch(error=>status(error.message));
  action('studioClearPhoto',()=>{project.photo='';project.corners=[];setPhoto();});
  action('studioResetCorners',()=>{project.corners=[];renderPhoto();});
  $('studioPhotoCanvas').onclick=event=>{
   if(!image)return;
   if(project.corners.length===4)return;
   const r=event.currentTarget.getBoundingClientRect();
   project.corners.push([(event.clientX-r.left)/r.width,(event.clientY-r.top)/r.height]);
   renderPhoto();
  };
  const canvas=$('studioModel');
  canvas.onpointerdown=event=>{dragging={last:event.clientX,start:event.clientX,moved:false};canvas.setPointerCapture(event.pointerId);};
  canvas.onpointermove=event=>{
   if(!dragging)return;
   if(Math.abs(event.clientX-dragging.start)>5)dragging.moved=true;
   if(dragging.moved){drawAngle+=(event.clientX-dragging.last)/170;renderPreviews();}
   dragging.last=event.clientX;
  };
  canvas.onpointerup=event=>{
   if(dragging&&!dragging.moved){
    const rect=canvas.getBoundingClientRect();
    const id=hitPanel((event.clientX-rect.left)*canvas.width/rect.width,(event.clientY-rect.top)*canvas.height/rect.height);
    if(id)perform(()=>togglePanel(id));
   }
   dragging=null;
  };
  canvas.onpointercancel=()=>{dragging=null;};
  action('studioRotate',()=>{drawAngle+=Math.PI/4;refresh();});
  action('studioAddProfile',()=>{project.parts.push({code:'',name:'',length:'',qty:1,stock:''});rows('parts');});
  action('studioAddGlass',()=>{project.glass.push({name:'',width:'',height:'',qty:1});rows('glass');});
  action('studioProposal',()=>print('proposal'));
  action('studioGlassPdf',()=>print('glass'));
  action('studioProductionPdf',()=>print('parts'));
  action('studioPublish',publish);action('studioCheck',check);action('studioShare',share);action('studioRevoke',revoke);action('studioAr',ar);
  $('studioAr').hidden=!window.ProfilX?.openStudioAr;
  window.addEventListener('afterprint',()=>document.body.classList.remove('studio-print'));
 }
 function photo(base64){
  if(!base64||!project)return;
  project.photo='data:image/jpeg;base64,'+base64;project.corners=[];setPhoto();
 }
 return {init,open,response,photo,saveWebDrawing,leave};
})();
