/* Global ProfilXProjects: project editor shared by Android and web. */
const ProfilXProjects = (() => {
 const systems = {
  folding: 'Katlanır cam balkon', sliding: 'Sürme cam balkon', guillotine: 'Giyotin cam balkon',
  tam: 'Tam Balkon · Vertiflex Clean Twin', pergola: 'Pergole', glassRoof: 'Cam tavan (sabit)', composite: 'Kompozit çizimi',
  bio: 'Biyoklimatik pergole', aldox: 'Aldox doğrama', c60: 'C60 kapı / pencere',
  pvc: 'PVC doğrama', thermal: 'Isı yalıtımlı doğrama', wind: 'Rüzgâr kırıcı'
 };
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
  parts: [], glass: [], photo: '', corners: [], approval: null
 });
 let project, image = null, drawAngle = -0.52, dragging = null, requestId = 0, webOwner = null;
 const requests = new Map();
 const status = message => { $('studioStatus').textContent = message; };
 const fields = {
  name: 'studioName', customer: 'studioCustomer', system: 'studioSystem', series: 'studioSeries',
  width: 'studioWidth', height: 'studioHeight', depth: 'studioDepth', panels: 'studioPanels',
  supports: 'studioSupports', color: 'studioColor', kerf: 'studioKerf', glassColor: 'studioGlassColor'
 };
 const number = (v, label, min, max, integer = false) => {
  if (v === '' || v == null) throw Error(label + ' girin.');
  const n = Number(v);
  if (!Number.isFinite(n) || n < min || n > max || integer && !Number.isInteger(n))
   throw Error(label + ' için geçerli bir değer girin.');
  return n;
 };
 function dims() {
  return {
   w: number(project.width, 'Genişlik', 100, project.drawingName ? 100000 : 50000) / 1000,
   h: number(project.height, 'Yükseklik', 100, project.drawingName ? 100000 : 15000) / 1000,
   d: roofs.has(project.system) ? number(project.depth, 'Açılım derinliği', 100, 30000) / 1000 : 0.09,
   n: number(project.panels, roofs.has(project.system) ? 'Panel sayısı' : 'Kanat / bölüm sayısı', 1, 48, true),
   b: roofs.has(project.system) ? number(project.supports, 'Modül sayısı', 1, 8, true) : 1
  };
 }
 function boxes() {
  const {w,h,d,n,b} = dims();
  const result = [];
  const t = Math.min(0.08, w / 9, h / 9, d / 3);
  const add = (x,y,z,a,c,e,material=0) => result.push({x,y,z,a,c,e,material});
  if (roofs.has(project.system)) {
   for (let i=0;i<=b;i++) {
    const x = Math.min(w-t,w*i/b);
    add(x,0,0,t,h,t); add(x,0,d-t,t,h,t); add(x,h-t,0,t,t,d);
   }
   add(0,h-t,0,w,t,t); add(0,h-t,d-t,w,t,t);
   const step = (d-2*Math.min(t,d/4)) / n;
   const gap = project.system === 'bio' ? Math.min(step * .15,.04) : .008;
   for (let i=0;i<n;i++) {
    add(t,h-t/2,t+i*step,Math.max(t,w-2*t),t/3,Math.max(step-gap,step/2),project.system==='glassRoof'?1:0);
   }
  } else {
   add(0,0,0,w,t,d); add(0,h-t,0,w,t,d);
   add(0,0,0,t,h,d); add(w-t,0,0,t,h,d);
   const vertical = project.system === 'guillotine' || project.system === 'tam';
   if (vertical) {
    for(let i=0;i<n;i++){
     const y=t+i*(h-2*t)/n;
     add(t,y,d*.2,w-2*t,t*.5,d*.7);
     add(t,y+t*.5,d*.45,w-2*t,Math.max(.001,(h-2*t)/n-t*.5),d*.1,1);
    }
   } else {
    for(let i=0;i<n;i++){
     const x=t+i*(w-2*t)/n, step=(w-2*t)/n, bar=Math.min(t*.55,step*.25);
     add(x,0,0,bar,h,d);
     add(x+bar,t,d*.45,Math.max(.001,step-bar),h-2*t,d*.1,project.system==='composite'?0:1);
    }
   }
  }
  return result;
 }
 const faces = [[0,1,2,3],[4,7,6,5],[0,4,5,1],[3,2,6,7],[1,5,6,2],[0,3,7,4]];
 const vertices = b => [[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]]
  .map(([x,y,z])=>[b.x+x*b.a,b.y+y*b.c,b.z+z*b.e]);
 function renderModel(canvas) {
  const ctx = canvas.getContext('2d');
  ctx.fillStyle='#0d2531';ctx.fillRect(0,0,canvas.width,canvas.height);
  const {w,h,d}=dims(), c=Math.cos(drawAngle), s=Math.sin(drawAngle);
  const projectPoint=([x,y,z])=>[c*(x-w/2)-s*(z-d/2),-.82*y+.48*(s*(x-w/2)+c*(z-d/2)),s*x+c*z];
  const model=boxes().flatMap(box=>{
   const points=vertices(box).map(projectPoint);
   return faces.map(face=>({points:face.map(i=>points[i]), material:box.material}));
  });
  const points=model.flatMap(f=>f.points);
  const xs=points.map(p=>p[0]),ys=points.map(p=>p[1]);
  const left=Math.min(...xs),top=Math.min(...ys),right=Math.max(...xs),bottom=Math.max(...ys);
  const scale=Math.min((canvas.width-84)/(right-left),(canvas.height-94)/(bottom-top));
  const x0=(canvas.width-(right-left)*scale)/2,y0=(canvas.height-(bottom-top)*scale)/2;
  const depth=f=>f.points.reduce((sum,p)=>sum+p[2],0)/4;
  model.sort((a,b)=>depth(b)-depth(a));
  for(const face of model){
   ctx.beginPath();
   face.points.forEach(([x,y],i)=>ctx[i?'lineTo':'moveTo'](x0+(x-left)*scale,y0+(y-top)*scale));
   ctx.closePath(); ctx.fillStyle=face.material?glassTint():project.color;ctx.fill();
   ctx.strokeStyle=face.material?'#99e7f2a0':'#c2e7eac0';ctx.stroke();
  }
  ctx.fillStyle='#e2f4fa';ctx.font='15px system-ui';
  ctx.fillText(fmt(w*1000)+' × '+fmt(h*1000)+' mm'+(roofs.has(project.system)?' · açılım '+fmt(d*1000)+' mm':''),22,canvas.height-15);
 }
 function bilinear(c,u,v){
  return [0,1].map(i=>c[0][i]*(1-u)*(1-v)+c[1][i]*u*(1-v)+c[2][i]*u*v+c[3][i]*(1-u)*v);
 }
 function renderPhoto() {
  const canvas=$('studioPhotoCanvas'),ctx=canvas.getContext('2d');
  ctx.clearRect(0,0,canvas.width,canvas.height);
  canvas.hidden=!image;
  if(!image)return;
  ctx.drawImage(image,0,0,canvas.width,canvas.height);
  const corners=project.corners;
  ctx.strokeStyle=project.color;ctx.lineWidth=Math.max(4,canvas.width/105);
  const point=([x,y])=>[x*canvas.width,y*canvas.height];
  function line(a,b){ctx.beginPath();ctx.moveTo(...point(a));ctx.lineTo(...point(b));ctx.stroke();}
  if(corners.length===4){
   ctx.fillStyle=(roofs.has(project.system)&&project.system!=='glassRoof')||project.system==='composite'?'#75d8ee35':glassTint();ctx.beginPath();
   corners.forEach((p,i)=>ctx[i?'lineTo':'moveTo'](...point(p)));ctx.closePath();ctx.fill();
   corners.forEach((p,i)=>line(p,corners[(i+1)%4]));
   const count=dims().n;
   for(let i=1;i<count;i++){
    const q=i/count;
    if(roofs.has(project.system)||project.system==='guillotine'||project.system==='tam')
     line(bilinear(corners,0,q),bilinear(corners,1,q));
    else line(bilinear(corners,q,0),bilinear(corners,q,1));
   }
  }
  ctx.fillStyle='#f6fcff';ctx.font=Math.max(15,canvas.width/54)+'px system-ui';
  corners.forEach((p,i)=>{const [x,y]=point(p);ctx.beginPath();ctx.arc(x,y,6,0,Math.PI*2);ctx.fill();ctx.fillText(String(i+1),x+9,y-8);});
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
  rows('parts');rows('glass');setPhoto();renderDrawingSource();refresh();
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
  try{renderModel($('studioModel'));renderPhoto();$('studioMeasureStatus').textContent='';}
  catch(error){$('studioMeasureStatus').textContent=error.message;}
  const current=approvalState();
  $('studioApprovalResult').textContent=current ? ({
   pending:'Müşteri onayı bekleniyor.', approved:'Müşteri onayladı.', changes:'Müşteri değişiklik istedi.'
  }[current.status]||'Bağlantı hazır.') : project.approval ? 'Proje değişti. Bu sürüm için yeni müşteri bağlantısı oluşturun.' : 'Müşteriye göndermek için bu sürüme bağlantı oluşturun.';
  const link=$('studioApprovalLink');link.hidden=!current;link.value=current?.url||'';
  $('studioShare').disabled=$('studioCheck').disabled=!current;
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
  const preserveApproval=state?.glassColor===undefined&&legacyApproval?.fingerprint===JSON.stringify(legacyFields);
  project={...defaults(),...(state||{})};
  if(!/^#[0-9a-f]{6}$/i.test(project.color))project.color='#3e4b53';
  project.id=typeof project.id==='string'&&/^[0-9a-f-]{36}$/.test(project.id)?project.id:newId();
  if(!systems[project.system])project.system='folding';
  if(!glazing[project.glassColor])project.glassColor='clear';
  if(preserveApproval)project.approval={...legacyApproval,fingerprint:fingerprint()};
  drawAngle=-.52;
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
  el('p','Cam rengi · '+glassFinish().name,root);
  drawFrameTable(root);
  if(type==='proposal'){
   const shot=el('img',null,root);
   shot.alt='Montaj önizlemesi';shot.src=jpg(image&&project.corners.length===4?$('studioPhotoCanvas'):$('studioModel'));
   if(shot.decode)await shot.decode();
   el('p','Bu görünüş ölçüye bağlı montaj önizlemesidir.',root);
  }else{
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
    if(project.glass.length){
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
  for(const material of [0,1]){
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
   meshes:[{primitives}],materials:[material(rgba,'OPAQUE'),material([...finish.rgb,finish.alpha],'BLEND')],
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
  for(const key of ['system','series','width','height','depth','panels','supports']){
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
   drawingName:data.drawingName||data.name,drawingWarning:data.drawingWarning||''};
  renderState();dims();
  status(project.glass.length?'Çizim ölçüleri ve '+project.glass.length+' cam satırı aktarıldı.':'Çizim ölçüleri aktarıldı.');
 }
 function init(){
  for(const [value,label] of Object.entries(systems))el('option',label,$('studioSystem')).value=value;
  for(const [value,finish] of Object.entries(glazing))el('option',finish.name,$('studioGlassColor')).value=value;
  for(const [key,id] of Object.entries(fields))$(id).oninput=()=>{project[key]=$(id).value;refresh();};
  const action=(id,fn)=>{$(id).onclick=async()=>{
   const button=$(id);button.disabled=true;
   try{await fn();}catch(error){status(error.message);}finally{button.disabled=false;refresh();}
  };};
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
  canvas.onpointerdown=event=>{dragging=event.clientX;canvas.setPointerCapture(event.pointerId);};
  canvas.onpointermove=event=>{if(dragging!==null){drawAngle+=(event.clientX-dragging)/170;dragging=event.clientX;refresh();}};
  canvas.onpointerup=canvas.onpointercancel=()=>{dragging=null;};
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
 return {init,open,response,photo,saveWebDrawing};
})();
