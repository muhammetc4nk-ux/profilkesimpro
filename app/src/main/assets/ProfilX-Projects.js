/* Global ProfilXProjects: project editor shared by Android and web. */
const ProfilXProjects = (() => {
 const systems = {
  folding: 'Katlanır cam balkon', sliding: 'Sürme cam balkon', guillotine: 'Giyotin cam balkon',
  vertiflexTwin: 'Albert Genau Vertiflex Twin · 3 panel',
  tam: 'Albert Genau Tambalkon · Temizlenebilir 3 panel', pergola: 'Pergole', glassRoof: 'Cam tavan (sabit)', composite: 'Kompozit çizimi',
  bio: 'Biyoklimatik pergole', aldox: 'Aldox doğrama', c60: 'C60 kapı / pencere',
  pvc: 'PVC doğrama', thermal: 'Isı yalıtımlı doğrama', wind: 'Rüzgâr kırıcı',
  screenFixed: 'Sabit sineklik', screenSlide: 'Sürme sineklik', screenHinged: 'Menteşeli sineklik',
  screenPleated: 'Plise sineklik', screenRoll: 'Stor sineklik'
 };
 const exampleLayouts={
  folding:[['Altı kanat · sola',3300,2050,6,'foldL'],['Sekiz kanat · iki yana',4160,2100,8,'foldR','foldL']],
  sliding:[['Üç raylı sürme · sola',2850,2220,3,'slideL'],['Dört kanat · iki yana',3600,2260,4,'slideR','slideL']],
  guillotine:[['Üçe bölünmüş teras camı',2950,2450,3,'up'],['İki panelli servis açıklığı',1750,1860,2,'up']],
  vertiflexTwin:[['Geniş teras · 3 panel',3250,2450,3],['Yemek alanı · 3 panel',2180,2150,3]],
  tam:[['Temizlenebilir balkon cephesi',3150,2400,3],['Dar balkon açıklığı',1820,2240,3]],
  wind:[['Teras korkuluğu',1940,1120,2],['Restoran önü',2750,1320,3]],
  pergola:[['Teras pergolesi · tek modül',3000,2440,7,null,null,2800,1],['Çift modüllü pergole',5400,2650,12,null,null,4300,2]],
  glassRoof:[['Sabit cam saçak',2700,2480,4,null,null,1650,1],['İki modüllü cam tavan',4650,2580,7,null,null,3200,2]],
  bio:[['Döner lamelli teras',3450,2500,11,'tilt',null,3200,1],['Çift açıklık · toplanır lamel',5400,2700,16,'retract',null,4000,2]],
  aldox:[['Aldox · sol menteşeli pencere',1080,1260,1,'swingL'],['Aldox · çift kanatlı kapı',1750,2260,2,'swingR','swingL']],
  c60:[['C60 · sabit yanlı giriş',1860,2230,2,'swingR','fixed'],['C60 · sağ açılır pencere',1150,1440,1,'swingR']],
  pvc:[['PVC · iki açılır kanat',1540,1380,2,'swingR','swingL'],['PVC · üç bölmeli pencere',2280,1650,3,'swingR','fixed']],
  thermal:[['Isı yalıtımlı · çift teras kapısı',1980,2350,2,'swingR','swingL'],['Isı yalıtımlı · sabit yanlı pencere',1860,1550,2,'swingR','fixed']],
  screenFixed:[['Sabit pencere sinekliği',820,1160,1],['Üç açıklıklı sineklik',2140,1200,3]],
  screenSlide:[['Sola sürülen sineklik',1610,2110,2,'slideL'],['Sağa sürülen sineklik',2200,2210,2,'slideR']],
  screenHinged:[['Sol menteşeli balkon sinekliği',910,2090,1,'swingL'],['Sağ menteşeli balkon sinekliği',990,2150,1,'swingR']],
  screenPleated:[['Tek taraflı plise',1030,2120,1,'foldL'],['Ortadan ayrılan çift plise',2140,2200,2,'foldR','foldL']],
  screenRoll:[['Yukarı sarılan pencere sinekliği',870,1290,1,'up'],['Yukarı sarılan dar sineklik',680,1080,1,'up']],
  composite:[['Dört panelli kompozit cephe',2950,2250,4],['Sekiz panelli kaplama',3750,2680,4,null,null,null,null,2]]
 };
 const isScreen = system => system.startsWith('screen');
 const roofs = new Set(['pergola', 'glassRoof', 'bio']);
 const glazing = {
  clear: {name:'Şeffaf',rgb:[.45,.83,.93],alpha:.38}, fume: {name:'Füme',rgb:[.35,.42,.48],alpha:.68},
  singleFume: {name:'Tek taraf füme',rgb:[.35,.42,.48],alpha:.42},
  bronze: {name:'Bronz',rgb:[.71,.48,.28],alpha:.62}, green: {name:'Yeşil',rgb:[.27,.65,.51],alpha:.58},
  blue: {name:'Mavi',rgb:[.29,.54,.79],alpha:.62}, matte: {name:'Mat',rgb:[.83,.90,.92],alpha:.86}
 };
 const glassFinish = (model=project) => {
  if(model.glassColor!=='custom')return glazing[model.glassColor]||glazing.clear;
  const color=model.glassTintColor||'#829597';
  return {name:'Özel renk',rgb:color.slice(1).match(/../g).map(hex=>parseInt(hex,16)/255),alpha:.45};
 };
 const glassTint = model => {
  const {rgb,alpha}=glassFinish(model);
  const linked=ProfilXMontage.linkedGiyotin(model.system);
  const clearTwin=linked&&model.glassColor==='clear';
  const color=clearTwin?[.72,.79,.80]:rgb;
  return 'rgba('+color.map(value=>Math.round(value*255)).join(',')+','+(clearTwin?.042:linked?1-Math.pow(1-alpha,.25):alpha)+')';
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
  id: newId(), name: '', customer: '', customerId:'', system: 'folding', series: '', width: 3000,
  height: 2400, depth: 2500, panels: 3, supports: 1, color: '#3e4b53', kerf: 3,
  source: '', drawingName: '', drawingWarning: '', frames: [], glassColor: 'clear',
  glassUnit: 'single', layoutRows: 1, panelSetup: {}, screenSizing: {}, screenMesh: null,
  parts: [], glass: [], photo: '', corners: [], layers: [], accessoryOnly:false,
  motionScope:'all', motionOrder:'together', motionSequence:[], profilePlacements:[],
  quote:{currency:'TRY',vat:0,included:false,prices:{},extras:[]}, approval: null
 });
 let savedAccessoryOptions=[], photoCornerDrag=null, publishing=false;
 let customerChoices=new Map(),customerTicket=0,customerTimer,whatsAppPrepared=null;
 const defaultPitch=Math.atan2(.48,.82), pitchLimit=Math.PI*.499;
 const clampPitch=value=>Math.max(-pitchLimit,Math.min(pitchLimit,value));
 let draftActive=false,draftTimer,lastDraftSnapshot='',draftPrefix;
 let project, image=null, drawAngle=-.52, drawPitch=defaultPitch, modelZoom=1, modelView=null, dragging=null, requestId=0, webOwner=null;
 const sceneOrigin={x:0,y:0,z:0,angle:0};
 const sceneLimit=100000;
 const sceneMaxSystems=8;
 const sceneFinishNames={frame:'Kasa ve raylar',seal:'Cam contası',handle:'Açma kolu',hinge:'Dönme menteşesi',runner:'Ray taşıyıcısı'};
 let selectedSystem='main', moveSystem=false, detailKey='', detailAngle=-.8;
 let selectedProfile='', profileSource='';
 let studioStep=0, motion={open:{},blind:{},tilt:{},layers:{}}, motionFrame=0, selectedPane=0, hitPolygons=[];
 let playbackRate=.5,playbackPaused=false,playbackLocked=false;
 let liveStream=null, liveTicket=0, cameraOffset=[0,0], cameraDrag=null, clipUrl='', clipBlob=null, clipJob=null;
 const overlayBuffer=document.createElement('canvas');
 overlayBuffer.width=760;overlayBuffer.height=460;
 const requests = new Map();
 const tambalkonLandscape=new Image();
 const compactTambalkon=matchMedia('(max-width: 520px)');
 const tambalkonProfileCodes={'137x127':'B15115','19x84':'B15117','61x74':'B15118',
  '18x50':'B15121','35x34':'B15114','117x28':'B15119','37x127':'B15139'};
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
 const isTambalkon=()=>project.system==='tam';
 const isLinked=()=>ProfilXMontage.linkedGiyotin(project.system);
 const isVertical=()=>['guillotine','tam','screenRoll','vertiflexTwin'].includes(project.system);
 function dims() {
  const result={
   w: number(project.width, 'Genişlik', 100, project.drawingName ? 100000 : 50000) / 1000,
   h: number(project.height, 'Yükseklik', 100, project.drawingName ? 100000 : 15000) / 1000,
   d: isLinked()?ProfilXVertiflexTwin.depth:roofs.has(project.system) ? number(project.depth, 'Açılım derinliği', 100, 30000) / 1000 : ProfilXMontage.previewDepth(project.system,project),
   n: isLinked()?3:number(project.panels, roofs.has(project.system) ? 'Panel sayısı' : 'Kanat / bölüm sayısı', 1, 48, true),
   b: roofs.has(project.system) ? number(project.supports, 'Modül sayısı', 1, 8, true) : 1,
   rows: isVertical()||roofs.has(project.system)?1:number(project.layoutRows,'Panel sıra sayısı',1,12,true)
  };
  if(result.rows*result.n>144)throw Error('En fazla 144 panel tanımlanabilir. Sıra veya sütun sayısını azaltın.');
  return result;
 }
 const visibleLayers=()=>project.layers.filter(layer=>layer.visible!==false);
 const boxes=(frame={})=>{
  const dim={...dims(),interior:isLinked(),accessoryOnly:project.accessoryOnly};
  return (project.accessoryOnly?[]:ProfilXMontage.geometry(project,dim,frame)).concat(
   visibleLayers().flatMap((layer,i)=>ProfilXFabrication.geometry(layer,dim,frame.layers?.[layer.id],i)),
   project.profilePlacements.flatMap(ProfilXMontage.profileGeometry));
 };
 const vertices=box=>ProfilXMontage.vertices(box);
 const faces=[[0,1,2,3],[4,7,6,5],[0,4,5,1],[3,2,6,7],[1,5,6,2],[0,3,7,4]];
 function canvasPath(ctx,points){
  ctx.beginPath();
  points.forEach(([x,y],i)=>ctx[i?'lineTo':'moveTo'](x,y));
  ctx.closePath();
 }
 function tambalkonBackdrop(ctx,W,H,bounds,d,toScreen){
  const sky=ctx.createLinearGradient(0,0,0,H);
  sky.addColorStop(0,'#3e515d');
  sky.addColorStop(.72,'#202f38');
  sky.addColorStop(1,'#111b24');
  ctx.fillStyle=sky;
  ctx.fillRect(0,0,W,H);
  const {x,y,w,h}=bounds;
  const rear=[[x,y+h,0],[x+w,y+h,0],[x+w,y+.013,0],[x,y+.013,0]].map(toScreen);
  const floor=[[x,y,0],[x+w,y,0],[x+w,y,d+h/3],[x,y,d+h/3]].map(toScreen);
  const floorGradient=ctx.createLinearGradient(0,Math.min(...floor.map(p=>p[1])),0,Math.max(...floor.map(p=>p[1]))+1);
  floorGradient.addColorStop(0,'#202425');
  floorGradient.addColorStop(1,'#77736c');
  canvasPath(ctx,floor);ctx.fillStyle=floorGradient;ctx.fill();
  ctx.save();
  canvasPath(ctx,rear);ctx.clip();
  const xs=rear.map(p=>p[0]),ys=rear.map(p=>p[1]);
  const left=Math.min(...xs),top=Math.min(...ys),width=Math.max(...xs)-left,height=Math.max(...ys)-top;
  if(tambalkonLandscape.naturalWidth){
   const im=tambalkonLandscape,scale=Math.max(width/im.naturalWidth,height/im.naturalHeight);
   const photoW=im.naturalWidth*scale,photoH=im.naturalHeight*scale;
   ctx.drawImage(im,left+(width-photoW)/2,top+(height-photoH)/2,photoW,photoH);
  }else{
   ctx.fillStyle='#a0b3bc';
   ctx.fillRect(left,top,width,height);
  }
  ctx.restore();
 }
 function tambalkonGlass(ctx,points,face,viewingOutside){
  const model=face.model;
  const {rgb,alpha}=glassFinish(model);
  const singleFume=model.glassColor==='singleFume';
  const clear=model.glassColor==='clear'||singleFume&&!face.glassExterior;
  const matte=model.glassColor==='matte', obscured=model.glassVisibility==='hidden'||matte;
  const tint=clear?[.68,.80,.83]:matte?[.78,.81,.81]:rgb;
  // Single-sided smoke belongs to the outer sheet. An opaque preview masks the view at that sheet.
  const paneAlpha=obscured?1:clear?.07:alpha;
  const coating=singleFume&&face.glassExterior;
  const sheetAlpha=face.edge ? .45 : singleFume ? (coating?paneAlpha:.035) : 1-Math.sqrt(1-paneAlpha);
  ctx.fillStyle='rgba('+tint.map(value=>Math.round(value*255)).join(',')+','+sheetAlpha+')';
  ctx.fill();
  if(face.edge)return;
  const xs=points.map(p=>p[0]),ys=points.map(p=>p[1]);
  const x=Math.min(...xs),y=Math.min(...ys),w=Math.max(...xs)-x,h=Math.max(...ys)-y;
  if(w<2||h<2)return;
  const reflection=ctx.createLinearGradient(x,y,x+w*.54,y+h);
  reflection.addColorStop(0,coating&&viewingOutside?'#eff9ff80':'#eff9ff56');
  reflection.addColorStop(.32,'#f5fbff12');
  reflection.addColorStop(.37,'#f5fbff06');
  reflection.addColorStop(.43,'#f7fbff32');
  reflection.addColorStop(.50,'#dcecf505');
  reflection.addColorStop(1,'#26394233');
  ctx.fillStyle=reflection;ctx.fill();
 }
 function renderModel(canvas, frame=motion, options={}){
  const ctx=canvas.getContext('2d'), W=canvas.width,H=canvas.height;
  ctx.clearRect(0,0,W,H);
  if(!options.transparent){
   const background=ctx.createLinearGradient(0,0,0,H);
   background.addColorStop(0,'#263d49');background.addColorStop(1,'#101f29');
   ctx.fillStyle=background;ctx.fillRect(0,0,W,H);
  }
  const capture=canvas.id==='studioModel', detail=options.detail;
  const angle=options.angle??drawAngle,c=Math.cos(angle),s=Math.sin(angle);
  const pitch=options.pitch??(detail?defaultPitch:drawPitch);
  const cp=Math.cos(pitch),sp=Math.sin(pitch);
  const projectPoint=([x,y,z])=>{
   if(options.front)return [x,-y,z];
   const depth=s*x+c*z;
   return [c*x-s*z,-cp*y+sp*depth,sp*y+cp*depth];
  };
  const assemblies=detail?[sceneAssemblies().find(item=>item.id===selectedSystem)]:options.assemblyId?sceneAssemblies().filter(item=>item.id===options.assemblyId):sceneAssemblies(options.front);
  const all=[];
  const outline=[];
  for(const assembly of assemblies){
   const geometry=assembly.geometry(frame);
   if(detail){
    const members=geometry.filter(box=>box.cadKey===detail||box.finishKey===detail);
    if(!members.length)return;
    const points=members.flatMap(box=>vertices(box));
    const minX=points.reduce((min,p)=>Math.min(min,p[0]),Infinity);
    const maxX=minX+.23;
    const minY=points.reduce((min,p)=>p[0]<=maxX?Math.min(min,p[1]):min,Infinity);
    const maxY=minY+.30;
    // Keep the first joint or a short length of an extrusion in view.
    for(const box of members){
     const local=vertices(box);
     if(local.every(([x])=>x>maxX)||local.every(([,y])=>y>maxY))continue;
     const projected=local.map(([x,y,z])=>projectPoint([Math.min(x,maxX),Math.min(y,maxY),assembly.interior?assembly.bounds.d-z:z]));
     outline.push(...projected);
     all.push({box,assembly,projected});
    }
    continue;
   }
   const transform=options.front||options.assemblyId?sceneTransform({...assembly,pose:sceneOrigin}):sceneTransform(assembly);
   const bounds=assembly.bounds,{x,y,w,h,d}=bounds;
   outline.push(...vertices({x,y,z:0,a:w,c:h,e:d}).map(transform).map(projectPoint));
   if(assembly.model.system==='folding'&&!assembly.model.accessoryOnly&&!options.front&&!options.transparent){
    const reach=w/Math.max(1,Number(assembly.model.panels));
    for(const xx of [x,x+w])for(const yy of [y,y+h])outline.push(projectPoint(transform([xx,yy,-reach])));
   }
   if(assembly.model.system==='tam'&&!options.front&&!options.transparent){
    // Reserve enough space for the tilted panes while the motor is moving.
    for(const xx of [x,x+w])for(const yy of [y,y+h/3])outline.push(projectPoint(transform([xx,yy,d+h/3+.10])));
   }
   for(const box of geometry){
    const projected=vertices(box).map(transform).map(projectPoint);
    if(!options.front&&(box.layer||box.profile||(assembly.model.system==='tam'&&box.cadKey==='handle')))outline.push(...projected);
    all.push({box,assembly,projected});
   }
  }
  let left=Infinity,top=Infinity,right=-Infinity,bottom=-Infinity;
  for(const [x,y] of outline){
   left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
  }
  const width=Math.max(.001,right-left),height=Math.max(.001,bottom-top);
  const frozen=capture?dragging?.view:null;
  const scale=frozen?.scale??Math.min((W*.85)/width,(H*.78)/height)*(options.scale??(capture?modelZoom:1));
  const x0=frozen?.x0??(W-width*scale)/2+(options.offset?.[0]||0)*W;
  const y0=frozen?.y0??(H-height*scale)/2+(options.offset?.[1]||0)*H;
  left=frozen?.left??left;top=frozen?.top??top;
  if(capture)modelView={scale,c,s,cp,sp,left,top,x0,y0};
  const screenPoint=([x,y])=>options.front?[(x-left)*W/width,(y-top)*H/height]:[x0+(x-left)*scale,y0+(y-top)*scale];
  if(!detail&&!options.transparent&&!options.front&&options.backdrop!==false&&assemblies.length===1&&!hasSceneLayout()&&isTambalkon()&&!project.accessoryOnly){
   const bounds=assemblies[0].bounds,transform=sceneTransform(assemblies[0]);
   tambalkonBackdrop(ctx,W,H,bounds,bounds.d,point=>screenPoint(projectPoint(transform(point))));
  }
  if(capture&&!detail&&!options.transparent){
   const assembly=assemblies.find(item=>item.id===selectedSystem);
   if(assembly?.model.system==='folding'&&!assembly.model.accessoryOnly){
    const {x,y,w,d}=assembly.bounds, transform=sceneTransform(assembly);
    const floor=Math.max(.2,w/Math.max(1,Number(assembly.model.panels)));
    const points=[[x,y,0],[x+w,y,0],[x+w,y,-floor],[x,y,-floor]].map(transform).map(projectPoint).map(screenPoint);
    canvasPath(ctx,points);ctx.fillStyle='#2d67784f';ctx.fill();ctx.strokeStyle='#75bcc376';ctx.lineWidth=1;ctx.stroke();
   }
  }
  const selectedCad=capture?detailKey||$('studioTwinProfile').value:'';
  const model=all.flatMap(({box,assembly,projected})=>{
   const glass=assembly.model.system==='tam'&&box.material===1&&box.panel&&!box.layer;
   const surfaces=(box.faces||faces).map((face,index)=>{
    const corners=face.map(i=>projected[i]);
    return {box,assembly,corners,z:corners.reduce((sum,p)=>sum+p[2],0)/corners.length,glass,edge:glass&&index>=2};
   });
   if(glass)surfaces.splice(surfaces[0].z<=surfaces[1].z?1:0,1);
   return surfaces;
  });
  model.sort((a,b)=>b.z-a.z);
  if(capture)hitPolygons=[];
  for(const {box,assembly,corners,glass,edge} of model){
   const points=corners.map(screenPoint), owner=assembly.model;
   const hardware=box.cadKey||box.finishKey;
   const selected=selectedCad&&assembly.id===selectedSystem&&hardware===selectedCad;
   canvasPath(ctx,points);
   if(glass)tambalkonGlass(ctx,points,{model:owner,edge,glassExterior:box.glassExterior},c<0);
   else{
    ctx.fillStyle=box.color?(box.cloth?box.color+'a5':box.color):box.material===1?glassTint(owner):box.material===2?'#e4e1d4':box.material===3?'#7b8685a8':owner.color;
    ctx.fill();
   }
   if(selected){ctx.fillStyle='#ffc46c';ctx.fill();}
   if(hardware||box.material===0){
    shadeSurface(ctx,corners,selected);
   }
   if(!box.cadKey){
    const selectedPart=capture&&box.profile&&box.profile===selectedProfile;
    ctx.strokeStyle=selectedPart?'#ffc46c':glass?'#e8f8f253':box.material===1?'#99e7f275':box.material===2?'#eee8d1a0':'#bfd8df48';
    ctx.lineWidth=selectedPart?2:1;ctx.stroke();
   }
   if(capture&&(moveSystem||(!box.cadKey&&(box.layer||box.panel||box.profile)))){
    const kind=moveSystem?'system':box.profile?'profile':box.layer?'layer':assembly.id==='main'?'panel':'system';
    hitPolygons.push({id:kind==='system'?assembly.id:box.profile||box.layer||box.panel,kind,points});
   }
  }
  if(capture&&moveSystem&&!detail){
   const assembly=assemblies.find(item=>item.id===selectedSystem);
   if(assembly){
    const {x,y,w,h,d}=assembly.bounds;
    const [sx,sy]=screenPoint(projectPoint(sceneTransform(assembly)([x+w/2,y+h,d/2])));
    ctx.fillStyle='#96f4e1';ctx.font='bold '+Math.round(W/49)+'px system-ui';ctx.textAlign='center';
    ctx.fillText(sceneName(assembly.id),Math.max(W*.13,Math.min(W*.87,sx)),Math.max(W*.04,sy-9),W*.85);
    ctx.textAlign='start';
   }
  }
  if(!detail&&!options.transparent&&!options.assemblyId){
   const font=isTambalkon()?Math.round(W/(W<H?23:43)):15;
   ctx.fillStyle='#e2f4fa';ctx.font=font+'px system-ui';
   const series=[drawingSystemLabel(),project.series,...sceneSystems().map(item=>systems[item.system])].filter(Boolean);
   const names=[...new Set(series)].join(' · ');
   ctx.fillText(names,font*1.45,H-font*2.4,W-font*2.9);
   ctx.fillText(sizeCaption()+' · '+projectSize(),font*1.45,H-font,W-font*2.9);
  }
 }
 function shadeSurface(ctx,points,selected){
  const [[x,y,z],[a,b,c],[d,e,f]]=points;
  const nx=(b-y)*(f-z)-(c-z)*(e-y),ny=(c-z)*(d-x)-(a-x)*(f-z);
  const nz=(a-x)*(e-y)-(b-y)*(d-x),length=Math.hypot(nx,ny,nz);
  if(!length)return;
  const light=Math.abs((nx*.38+ny*.5+nz*.78)/length);
  const shade=light>.47?255:0,opacity=Math.abs(light-.47)*(selected?.38:.69);
  ctx.fillStyle=`rgba(${shade},${shade},${shade},${opacity})`;ctx.fill();
 }
 function hitModel(x,y){
  for(let k=hitPolygons.length-1;k>=0;k--){
   const {id,kind,points}=hitPolygons[k];
   let inside=false;
   for(let i=0,j=points.length-1;i<points.length;j=i++){
    const [xi,yi]=points[i],[xj,yj]=points[j];
    if((yi>y)!==(yj>y)&&x<(xj-xi)*(y-yi)/(yj-yi)+xi)inside=!inside;
   }
   if(inside)return {id,kind};
  }
  return null;
 }
 function photoFit(W,H){
  const fit=Math.min(W/image.width,H/image.height),fw=image.width*fit,fh=image.height*fit;
  return {fw,fh,ox:(W-fw)/2,oy:(H-fh)/2};
 }
 function photoPoint(event){
  const target=$('studioPhotoCanvas'),r=target.getBoundingClientRect();
  const {fw,fh,ox,oy}=photoFit(target.width,target.height);
  const x=((event.clientX-r.left-target.clientLeft)*target.width/target.clientWidth-ox)/fw;
  const y=((event.clientY-r.top-target.clientTop)*target.height/target.clientHeight-oy)/fh;
  return [Math.max(0,Math.min(1,x)),Math.max(0,Math.min(1,y))];
 }
 function drawPhotoInto(canvas, frame, markers){
  const ctx=canvas.getContext('2d'),W=canvas.width,H=canvas.height;
  ctx.clearRect(0,0,W,H);
  if(!image)return;
  const {fw,fh,ox,oy}=photoFit(W,H);
  ctx.fillStyle='#0d2531';ctx.fillRect(0,0,W,H);ctx.drawImage(image,ox,oy,fw,fh);
  const corners=project.corners.map(([x,y])=>[ox+x*fw,oy+y*fh]);
  if(corners.length===4){
   renderModel(overlayBuffer,frame,{transparent:true,front:true});
   ProfilXFabrication.warp(ctx,overlayBuffer,corners);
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
   canvas.style.setProperty('--studio-photo-ratio',canvas.width/canvas.height);
   refresh();
  };
  next.onerror=()=>{if(project.photo===current){renderPhoto();status('Montaj fotoğrafı okunamadı. Bir JPG veya PNG seçin.');}};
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
  const url=URL.createObjectURL(file),photo=new Image();
  try{
   if(photo.decode){photo.src=url;await photo.decode();}
   else await new Promise((resolve,reject)=>{photo.onload=resolve;photo.onerror=reject;photo.src=url;});
  }
  catch(error){URL.revokeObjectURL(url);throw Error('Montaj fotoğrafı okunamadı. Bir JPG veya PNG seçin.');}
  try{
   const canvas=document.createElement('canvas');
   const ratio=Math.min(1,1000/Math.max(photo.width,photo.height));
   canvas.width=Math.max(1,Math.round(photo.width*ratio));canvas.height=Math.max(1,Math.round(photo.height*ratio));
   canvas.getContext('2d').drawImage(photo,0,0,canvas.width,canvas.height);
   project.photo=jpg(canvas,1000,.77);project.corners=[];setPhoto();
  }finally{URL.revokeObjectURL(url);}
 }
 function rows(kind) {
  const profile=kind==='parts', parent=$(profile?'studioProfiles':'studioGlass');
  parent.replaceChildren();
  project[kind].forEach((row,index)=>{
   const tr=el('tr',null,parent);
   if(profile)sectionThumb(el('td',null,tr),row.code,row.shape);
   for(const [name,label] of (profile?[
    ['code','Profil kodu'],['name','Profil adı'],['length','Kesim (mm)'],['qty','Adet'],['stock','Stok (mm)']
   ]:[['name','Cam tipi / işaret'],['width','Net en (mm)'],['height','Net boy (mm)'],['qty','Adet']])){
    const input=el('input',null,el('td',null,tr));
    input.setAttribute('aria-label',label+' '+(index+1));
    const shaped=!profile&&Array.isArray(row.outline)&&['width','height'].includes(name);
    input.value=shaped?'':row[name]??'';
    if(shaped){input.disabled=true;input.placeholder='Şekilli';}
    if(!['code','name'].includes(name)){input.type='number';input.min='0';input.step=name==='qty'?'1':'0.1';}
    input.oninput=()=>{row[name]=input.value;if(name==='code'){tr.firstChild.replaceChildren();sectionThumb(tr.firstChild,row.code,row.shape);}refresh();};
   }
   if(!profile){
    control(el('td',null,tr),'Renk',row.color||'',v=>{row.color=v;refresh();},[['','Proje rengi'],...Object.entries(glazing).map(([k,v])=>[k,v.name])]);
    control(el('td',null,tr),'Yapı',row.unit||'',v=>{row.unit=v;refresh();},[['','Projeden'],['single','Tek cam'],['insulated','Isıcam']]);
    control(el('td',null,tr),'Kombinasyon',row.combo||'',v=>{row.combo=v;refresh();});
    control(el('td',null,tr),'Jaluzi',row.blind||'',v=>{row.blind=v;refresh();},[['','Panelden'],['yes','Var'],['no','Yok']]);
   }
   const remove=el('button','Kaldır',el('td',null,tr));remove.type='button';
   remove.onclick=()=>{project[kind].splice(index,1);rows(kind);refresh();};
  });
 }
 function renderExampleChoices(){
  const select=$('studioExample');select.replaceChildren();
  el('option','Örnek seçin',select).value='';
  exampleLayouts[project.system].forEach(([label],i)=>el('option',label,select).value=String(i+1));
 }
 function applyExample(){
  const index=Number($('studioExample').value)-1;
  if(index<0)return;
  const [label,width,height,count,last,first=last,depth=project.depth,supports=1,rows=1]=exampleLayouts[project.system][index];
  if((project.parts.length||project.glass.length||project.frames.length)&&
     !window.confirm('Örnek çizim mevcut ölçülerin ve imalat listesinin yerine geçecek. Devam edilsin mi?')){renderExampleChoices();return;}
  const setup={};
  for(let id=1;id<=count;id++){
   const value=id<=Math.floor(count/2)?first:last;
   if(value)setup[id]={motion:value};
  }
  Object.assign(project,{width,height,depth:depth??project.depth,supports:supports??1,panels:count,layoutRows:rows,panelSetup:setup,
   frames:[],parts:[],glass:[],screenSizing:{},screenMesh:null,source:'',drawingName:'',drawingWarning:''});
  resetMotion();renderState();$('studioExample').value=String(index+1);status(label+' yüklendi. Ölçüleri ve kanat yönlerini düzenleyebilirsin.');
 }
 function renderState(){
  if(isLinked()){project.panels=3;project.glassUnit='insulated';}
  for(const [key,id] of Object.entries(fields))$(id).value=project[key]??'';
  renderExampleChoices();syncStudioColor();
  $('studioCladding').value=project.claddingColor||project.color;syncCladdingColor();
  $('studioTwinProfileGroup').hidden=!isLinked()||isTambalkon();
  $('studioTambalkonControls').hidden=!isTambalkon();
  const profileSelect=$('studioTwinProfile');
  profileSelect.value='';
  for(const button of $('studioTamProfileList').children)button.setAttribute('aria-pressed','false');
  syncTambalkonColors();
  for(const [key,id] of Object.entries(screenFields))$(id).value=project.screenSizing?.[key]??(key==='qty'?1:'');
  rows('parts');rows('glass');setPhoto();renderDrawingSource();renderPanelSetup();renderLayerList();renderSceneEditor();refresh();
 }
 function syncTambalkonColors(){
  $('studioLiveProfileColor').value=project.color;syncLiveColor();syncStudioColor();
  $('studioLiveGlassColor').value=project.glassColor;
  $('studioGlassVisibility').value=project.glassVisibility||'visible';
  $('studioCustomGlassColor').value=project.glassTintColor||'#829597';
  $('studioInitialCustomGlass').value=$('studioCustomGlassColor').value;
  $('studioInitialCustomGlassGroup').hidden=$('studioCustomGlassGroup').hidden=project.glassColor!=='custom';
 }
 const previewRevision=()=>isTambalkon()||sceneSystems().some(item=>item.system==='tam')?3:2;
 function approvalState(){
  const state=project.approval;
  return state && state.fingerprint===fingerprint() ? state : null;
 }
 function fingerprint(){
  const {approval,...data}=project;
  return JSON.stringify(data);
 }
 function drawingSystemLabel(){
  if(!project.accessoryOnly)return systems[project.system];
  if(project.layers.length&&project.layers.every(layer=>layer.kind==='zip'))return 'ZIP perde';
  if(project.layers.length&&project.layers.every(layer=>layer.kind==='screen'))return 'Sineklik';
  return 'Sineklik ve ZIP perde';
 }
 function refresh(){
  scheduleDraft();
  const isRoof=roofs.has(project.system);
  $('studioCladdingControls').hidden=project.system!=='composite';
  $('studioDepthGroup').hidden=$('studioSupportsGroup').hidden=!isRoof;
  $('studioBaseMeasure').hidden=$('studioBaseDrawing').hidden=project.accessoryOnly;
  const accessoryKind=project.accessoryOnly&&drawingSystemLabel();
  $('studioSystem').disabled=Boolean(project.configuredDrawing);
  const label=accessoryKind||systems[project.system];
  $('studioDrawingHeading').textContent=project.configuredDrawing?label+' çizimi':'3B montaj sahnesi';
  const slidingPleat=project.system==='sliding'&&!project.accessoryOnly;
  $('studioAddSlidingPleat').hidden=!slidingPleat;
  $('studioSlidingClearance').hidden=!slidingPleat;
  $('studioAccessoryTitle').textContent=(accessoryKind||'Sineklik ve ZIP perde')+' çizimi';
  $('studioAccessoryHelp').textContent=project.accessoryOnly?'Marka, seri ve dış ölçüleri seçin. Bir ana sistem de eklemek için aşağıdaki kutunun işaretini kaldırın.':'Sineklik veya ZIP perde çizimini ana montaja ekleyin.';
  if(document.body.dataset.route==='project')$('pageTitle').textContent=project.configuredDrawing||accessoryKind
   ? label+' · Çizim' : 'Projeler ve montaj';
  $('studioPanelLabel').textContent=isRoof?'Panel / lamel sayısı':'Kanat / bölüm sayısı';
  try{updateConnections();renderPreviews();$('studioMeasureStatus').textContent='';}
  catch(error){$('studioMeasureStatus').textContent=error.message;}
  const current=approvalState();
  $('studioApprovalResult').textContent=current ? ({
   pending:'Müşteri onayı bekleniyor.', approved:'Müşteri onayladı.', changes:'Müşteri değişiklik istedi.'
  }[current.status]||'Bağlantı hazır.') : project.approval ? 'Proje değişti. Bu sürüm için yeni müşteri bağlantısı oluşturun.' : 'Müşteriye göndermek için bu sürüme bağlantı oluşturun.';
  const link=$('studioApprovalLink');link.hidden=!current;link.value=current?.url||'';
  $('studioShare').disabled=$('studioCheck').disabled=!current;
  const ready=$('studioWhatsAppLink');
  ready.hidden=!whatsAppPrepared||whatsAppPrepared.approval!==current?.token||whatsAppPrepared.recipient!==project.customerId;
  if(ready.hidden)ready.removeAttribute('href');
  const screen=isScreen(project.system)||project.accessoryOnly;
  $('studioGlass').closest('.studio-scroll').hidden=screen;
  $('studioGlassColor').closest('label').hidden=screen;
  $('studioAddGlass').hidden=$('studioGlassPdf').hidden=screen;
  $('studioScreenCut').hidden=project.accessoryOnly||!screen;
  $('studioMainPanels').hidden=project.accessoryOnly;
  $('studioProfiles').closest('.studio-scroll').hidden=project.accessoryOnly;
  $('studioAddProfile').hidden=project.accessoryOnly;
  $('studioImportCuts').hidden=project.accessoryOnly;
  if(studioStep===3)quoteTotal();
  $('studioScreenResult').textContent=screen&&validScreenMesh()
   ? 'Tül · '+fmt(project.screenMesh.width)+' × '+fmt(project.screenMesh.height)+' mm · '+project.screenMesh.qty+' adet' : '';
  if(studioStep===4)updateCatalogStatus();
  $('studioMaterialHint').textContent=screen?'Kasa paylarını kullandığınız serinin imalat föyünden alın.'
   :'İmalat için çizimdeki net cam ve profil ölçülerini kontrol edin.';
 }
 function draftName(model){
  return model.name.trim()||((model.accessoryOnly?'Aksesuar':systems[model.system])+' · 3B taslak '+model.id.slice(0,5));
 }
 function scheduleDraft(){
  if(!draftActive)return;
  clearTimeout(draftTimer);
  draftTimer=setTimeout(flushDraft,380);
 }
 function flushDraft(){
  clearTimeout(draftTimer);
  if(!draftActive||!project)return;
  try{
   dims();
   const snapshot=JSON.stringify({...project,preview3d:true});
   if(snapshot===lastDraftSnapshot)return;
   if(window.ProfilX?.saveProjectDraft){
    window.ProfilX.saveProjectDraft(draftName(project),snapshot);
   }else if(!window.ProfilX&&draftPrefix){
    const key=draftPrefix+project.id;
    localStorage.setItem(key,snapshot);
    localStorage.setItem('profilx.scene-time:'+key,String(Date.now()));
   }else return;
   lastDraftSnapshot=snapshot;
   $('studioDraftStatus').textContent='3B çizim Geçmiş’e kaydedildi.';
  }catch(error){
   $('studioDraftStatus').textContent='Taslak henüz kaydedilemedi. Ölçüleri ve cihazdaki depolama alanını kontrol edin.';
  }
 }
 async function localSceneHistory(){
  const prefix=await webProjectPrefix();
  const cleared = Number(localStorage.getItem('profilx.scene-history-cleared:' + prefix)) || -1;
  return Object.keys(localStorage).filter(key=>key.startsWith(prefix)&&!key.startsWith(prefix+'drawing:')).flatMap(key=>{
   try{
    const snapshot=localStorage.getItem(key),model=JSON.parse(snapshot);
    if(!model?.id||!systems[model.system])return [];
    const savedAt=Number(localStorage.getItem('profilx.scene-time:'+key))||0;
    if(savedAt<=cleared)return [];
    return [{id:'project:'+model.id,kind:'Proje ve montaj',folder:draftName(model),savedAt,
     fields:{workspaceMode:'project',workspaceSnapshot:snapshot}}];
   }catch(error){return [];}
  });
 }
 async function clearLocalSceneHistory(){
  const prefix=await webProjectPrefix();
  localStorage.setItem('profilx.scene-history-cleared:'+prefix,String(Date.now()));
 }
 async function save(fromScene=false){
  dims();
  if(!project.name.trim()){
   if(fromScene){setStep(0,false);$('studioName').focus();}
   throw Error('Proje / klasör adı girin.');
  }
  const snapshot=JSON.stringify(fromScene?{...project,preview3d:true}:project);
  if(window.ProfilX?.saveOperation) window.ProfilX.saveOperation('project',project.name,snapshot);
  else {
   const prefix=await webProjectPrefix();
   localStorage.setItem(prefix+project.id,snapshot);
   localStorage.setItem('profilx.scene-time:'+prefix+project.id,String(Date.now()));
   await savedProjects();
  }
  lastDraftSnapshot=JSON.stringify({...project,preview3d:true});
  status('Proje kaydı oluşturuldu.');
 }
 async function webProjectPrefix(){
  if(!webOwner)webOwner=request('identity',{}).then(value=>value.owner).catch(error=>{webOwner=null;throw error;});
  draftPrefix='profilx.project.'+await webOwner+'.';
  return draftPrefix;
 }
 async function savedProjects(){
  if(window.ProfilX)return;
  const prefix=await webProjectPrefix(), select=$('studioSaved');
  select.replaceChildren();el('option','Kayıt seçin',select).value='';
  for(const key of Object.keys(localStorage).filter(key=>key.startsWith(prefix))){
   const saved=JSON.parse(localStorage.getItem(key));
   if(!key.startsWith(prefix+'drawing:')&&saved?.id&&systems[saved.system])el('option',draftName(saved),select).value=key;
  }
  $('studioSavedLabel').hidden=select.options.length<2;
 }
 let dealerVerified=false, dealerRequest=null;
 function isDealerDesign(model){
  return model?.system==='tam'||model?.system==='vertiflexTwin'||/albert\s*genau/i.test(model?.series||'');
 }
 function hasDealerDesign(state){
  return isDealerDesign(state)||(Array.isArray(state?.sceneSystems)&&state.sceneSystems.some(isDealerDesign));
 }
 function desktopDealerAccess(){
  return new Promise(resolve=>{
   const dialog=el('dialog',null,document.body),form=el('form',null,dialog);
   const label=el('label','Albert klasör şifresi ',form),field=el('input',null,label);
   field.type='password';field.required=true;field.maxLength=128;field.autocomplete='off';
   const notice=el('p','',form);notice.setAttribute('role','status');
   const submit=el('button','Çizime devam et',form);
   const cancel=el('button','Vazgeç',form);cancel.type='button';cancel.onclick=()=>dialog.close();
   dialog.setAttribute('aria-label','Albert Genau 3B tasarım');
   dialog.onclose=()=>{field.value='';resolve(dialog.returnValue==='verified');dialog.remove();};
   form.onsubmit=async event=>{
    event.preventDefault();submit.disabled=true;
    const body=new URLSearchParams({password:field.value});field.value='';
    try{
     const reply=await fetch('/api/desktop-dealer',{method:'POST',body});
     if(!dialog.open)return;
     if(reply.ok){dialog.close('verified');return;}
     notice.textContent=({401:'OptiProfil hesabınıza giriş yapın.',403:'Şifre hatalı.',
      429:'Bir süre sonra yeniden deneyin.'})[reply.status]||'Şifre şu anda doğrulanamadı.';
    }catch{notice.textContent='Şifre şu anda doğrulanamadı.';}
    finally{submit.disabled=false;if(dialog.open)field.focus();}
   };
   dialog.showModal();
  });
 }
 function verifyDealerDesign(fresh=false){
  if(dealerVerified&&!fresh)return Promise.resolve(true);
  if(dealerRequest)return dealerRequest;
  if(window.ProfilX){
   if(!window.ProfilX.studioDealerAccess){
    status('Albert Genau çizimi için ProfilX uygulamasını güncelleyin.');
    return Promise.resolve(false);
   }
   dealerRequest=nativeDrawing('studioDealerAccess');
  }else dealerRequest=desktopDealerAccess();
  dealerRequest=dealerRequest.catch(error=>{status(error.message);return false;}).finally(()=>{dealerRequest=null;});
  return dealerRequest;
 }
 async function authorizeDesign(state,owner){
  if(!hasDealerDesign(state)||dealerVerified)return true;
  const allowed=await verifyDealerDesign();
  if(!allowed||project!==owner)return false;
  dealerVerified=true;
  return true;
 }
 function open(state,step=0){
  if(!hasDealerDesign(state)){dealerVerified=false;loadProject(state,step);return;}
  if(!project)loadProject(null);
  const owner=project;
  verifyDealerDesign(true).then(allowed=>{
   if(!allowed||project!==owner)return;
   dealerVerified=true;
   loadProject(state,step);
  }).catch(error=>status(error.message));
 }
 async function openConfigured(state,enter){
  const owner=project;
  if(hasDealerDesign(state)){
   if(!await verifyDealerDesign(true)||project!==owner)return;
   dealerVerified=true;
  }else dealerVerified=false;
  enter();
  loadProject(state,2);
 }
 function loadProject(state,step=0){
  flushDraft();draftActive=false;lastDraftSnapshot='';
  $('studioDraftStatus').textContent='';
  const {approval:legacyApproval,...legacyFields}=state||{};
  const preview3d=legacyFields.preview3d===true;
  delete legacyFields.preview3d;
  const preserveApproval=(state?.glassColor===undefined||state?.panelSetup===undefined)
   ||state?.layers===undefined||state?.customerId===undefined||state?.profilePlacements===undefined||state?.motionScope===undefined;
  const restoreApproval=preserveApproval&&legacyApproval?.fingerprint===JSON.stringify(legacyFields);
  project={...defaults(),...legacyFields,approval:legacyApproval??null};
  if(project.glassVisibility!=='hidden')delete project.glassVisibility;
  if(!/^#[0-9a-f]{6}$/i.test(project.color))project.color='#3e4b53';
  if(!/^#[0-9a-f]{6}$/i.test(project.claddingColor||''))delete project.claddingColor;
  project.id=typeof project.id==='string'&&/^[0-9a-f-]{36}$/.test(project.id)?project.id:newId();
  if(!systems[project.system])project.system='folding';
  if(project.glassColor==='custom'){
   if(!/^#[0-9a-f]{6}$/i.test(project.glassTintColor??''))project.glassTintColor='#829597';
  }else if(!glazing[project.glassColor])project.glassColor='clear';
  if(state?.glassUnit===undefined&&(project.system==='tam'||/AB40T|ısıcam/i.test(project.series)))project.glassUnit='insulated';
  if(!project.panelSetup||Array.isArray(project.panelSetup))project.panelSetup={};
  if(!project.screenSizing||Array.isArray(project.screenSizing))project.screenSizing={};
  project.layers=Array.isArray(project.layers)?project.layers.filter(layer=>layer&&ProfilXFabrication.get(layer.catalog)).slice(0,12).map(layer=>({
   ...layer,z:layer.kind==='zip'&&!project.accessoryOnly?Math.max(0,Number(layer.z)||0):layer.z??0,
   parts:layer.parts||{},profileColor:/^#[0-9a-f]{6}$/i.test(layer.profileColor)?layer.profileColor:'#3e4b53',
   fabricColor:/^#[0-9a-f]{6}$/i.test(layer.fabricColor)?layer.fabricColor:'#42494e'
  })):[];
  if(!project.layers.length)project.accessoryOnly=false;
  if(!validScenePose(project.scenePose))delete project.scenePose;
  if(Array.isArray(project.sceneSystems)){
   const ids=new Set();
   project.sceneSystems=project.sceneSystems.filter(item=>{
    if(!validSceneSystem(item)||ids.has(item.id))return false;
    ids.add(item.id);return true;
   }).slice(0,sceneMaxSystems);
  }else delete project.sceneSystems;
  const savedConnections=project.sceneConnections;
  delete project.sceneConnections;
  if(savedConnections&&typeof savedConnections==='object'){
   const ids=new Set(['main',...sceneSystems().map(item=>item.id)]);
   for(const [id,rule] of Object.entries(savedConnections)){
    if(ids.has(id)&&ids.has(rule?.anchor)&&['left','right'].includes(rule.side)&&[0,45,-45,90,-90].includes(rule.turn)&&!connectionCycle(id,rule.anchor)){
     (project.sceneConnections??={})[id]=rule;
    }
   }
  }
  selectedSystem='main';moveSystem=false;detailKey='';detailAngle=-.8;
  $('studioSceneEditor').open=false;
  sceneMessage('');
  if(!/^[0-9a-f-]{36}$/.test(project.customerId||''))project.customerId='';
  customerTicket++;clearTimeout(customerTimer);customerChoices=new Map();whatsAppPrepared=null;
  $('studioCustomerSearch').value='';
  $('studioArLaunch').hidden=true;
  project.motionScope=['all','base','layers'].includes(project.motionScope)?project.motionScope:'all';
  project.motionOrder=['together','baseFirst','layersFirst','custom'].includes(project.motionOrder)?project.motionOrder:'together';
  project.motionSequence=Array.isArray(project.motionSequence)?project.motionSequence.filter(code=>typeof code==='string').slice(0,156):[];
  project.profilePlacements=Array.isArray(project.profilePlacements)?project.profilePlacements.filter(validPlacement).slice(0,24):[];
  $('studioMotionScope').value=project.motionScope;$('studioMotionOrder').value=project.motionOrder;
  selectedProfile='';profileSource='';$('studioProfileEditor').open=false;
  if(!project.quote?.prices||!Array.isArray(project.quote.extras))project.quote=defaults().quote;
  if(restoreApproval)project.approval={...legacyApproval,fingerprint:fingerprint()};
  leave();clearClip();resetMotion();selectedPane=0;
  drawAngle=-.52;drawPitch=defaultPitch;modelZoom=1;dragging=null;
  setStep(0,false);
  renderState();
  if(step===4){
   if(project.approval?.status==='approved')project.approval={...project.approval,fingerprint:fingerprint()};
   setStep(4);
  }else if(step===2||preview3d)setStep(2);
  status('');
  if(!window.ProfilX)savedProjects().then(flushDraft).catch(error=>status(error.message));
  drawingOptions().catch(error=>{$('studioDrawingStatus').textContent=error.message;});
  accessoryOptions().catch(error=>status(error.message));
 }
 function docRows(kind){
  if(kind!=='glass')return allParts();
  const generated=!project.glass.length&&catalogGlass(true);
  const glass=generated?[generated]:project.glass;
  if(!glass.length)throw Error('En az bir net cam ölçüsü girin.');
  return glass.map(row=>{
   const name=String(row.name||'').trim();
   if(!name)throw Error('Cam tipi veya işareti girin.');
   const qty=number(row.qty,'Cam adedi',1,1000,true), meta=glassDetails(row);
   if(Array.isArray(row.outline))return [name,'Şekilli','Şekilli',qty,meta.color,meta.unit,meta.combo,meta.blind];
   return [name,number(row.width,'Net cam eni',.1,100000),number(row.height,'Net cam boyu',.1,100000),
    qty,meta.color,meta.unit,meta.combo,meta.blind];
  });
 }
 function optimize(rows){
  const kerf=number(project.kerf,'Testere payı',0,50),groups=new Map();
  let count=0;
  for(const {code,source,length,qty,stock,color} of rows){
   const key=JSON.stringify([source||'',code,color,stock]);
   const group=groups.get(key)||{source,color,stock,cuts:[]};
   count+=qty;
   if(count>3000)throw Error('Bir planda en fazla 3000 parça yerleştirilebilir.');
   if(length+kerf>stock+1e-7)throw Error(code+' kesimi stok boyuna sığmıyor.');
   group.cuts.push({code,l:length,qty,material:'profile'});
   groups.set(key,group);
  }
  return [...groups.values()].flatMap(({color,stock,source,cuts})=>Workshop.pack(cuts,stock,kerf).flatMap(
   ({code,bars,tooLong,optimal})=>{
    if(tooLong.length)throw Error(code+' kesimi stok boyuna sığmıyor.');
    return bars.map(({pieces,left},i)=>({code,color,stock,source,optimal,index:i+1,
     cuts:pieces.map(piece=>piece.l),left:left/100,kerf}));
   }));
 }
 function table(parent, headers, rows){
  const t=el('table',null,parent), head=el('tr',null,el('thead',null,t)), b=el('tbody',null,t);
  headers.forEach(h=>el('th',h,head));
  rows.forEach(row=>{const tr=el('tr',null,b);row.forEach(v=>el('td',typeof v==='number'?fmt(v):v,tr));});
 }
 function zipOnly(){
  return project.accessoryOnly&&project.layers.length>0&&project.layers.every(layer=>layer.kind==='zip');
 }
 async function downloadZipPdf(projectName=project.name){
  window.showProfilXPdfStatus('ZIP perde PDF’i hazırlanıyor…',true);
  await new Promise(resolve=>requestAnimationFrame(()=>setTimeout(resolve,0)));
  try{
   const cuts=[];
   const layers=project.layers.map(layer=>{
    const spec=ProfilXFabrication.get(layer.catalog);
    const width=number(layer.width,'En (mm)',100,10000),height=number(layer.height,'Boy (mm)',100,10000);
    const qty=number(layer.qty,'Sistem adedi',1,99,true);
    const partial=!ProfilXFabrication.complete(spec);
    const data=partial?null:ProfilXFabrication.calculate(layer);
    const parts=data?data.partList:ProfilXFabrication.verifiedCuts(layer);
    if(data)cuts.push(...parts);
    return {width,height,partial,profileColor:layer.profileColor,fabricColor:layer.fabricColor,
     title:accessoryName(layer)+' · '+spec.brand+' '+spec.model,
     details:qty+' adet · Profil '+layer.profileColor.toUpperCase()+' · '+layer.fabric+' '+layer.fabricColor.toUpperCase(),
     fabric:data?'Kumaş kesimi '+fmt(data.fabric.w)+' × '+fmt(data.fabric.h)+' mm · '+data.fabric.qty+' adet':'',
     note:data?data.note:'Çizim çıktısı. Tam imalat kesim tablosu doğrulanamadı.',
     parts:parts.map(part=>({...part,path:ProfilXFabrication.shapes[part.shape]}))};
   });
   const blob=ProfilXZipPdf.render({name:projectName,layers,bars:cuts.length?optimize(cuts):[]});
   if(blob.size>16*1024*1024)throw Error('PDF çok büyük. ZIP perde çizimlerini ayrı ayrı indirin.');
   const name=('ZIP perde - '+projectName.trim()).replace(/[<>:"/\\|?*\x00-\x1f]/g,'-').slice(0,98)+'.pdf';
   if(window.ProfilX?.saveWorkspacePdf){
    const encoded=await new Promise((resolve,reject)=>{
     const reader=new FileReader();reader.onload=()=>resolve(String(reader.result).split(',')[1]);
     reader.onerror=()=>reject(Error('PDF dosyası okunamadı.'));reader.readAsDataURL(blob);
    });
    window.ProfilX.saveWorkspacePdf(name,encoded);
   }else{
    const url=URL.createObjectURL(blob),link=el('a',null,document.body);link.href=url;link.download=name;
    link.click();link.remove();setTimeout(()=>URL.revokeObjectURL(url),90000);
    window.showProfilXPdfStatus('PDF indirmesi başlatıldı · '+name);
   }
   if(window.ProfilX?.saveOperation)window.ProfilX.saveOperation('project',project.name,JSON.stringify(project));
  }catch(error){window.showProfilXPdfStatus(error.message,false,true);throw error;}
 }
 async function print(type){
  dims();
  const reportName=project.name.trim()||(type==='parts'?(project.drawingName||drawingSystemLabel()+' çizimi'):'');
  if(!reportName)throw Error('Proje / klasör adı girin.');
  if(type==='parts'&&zipOnly()&&!sceneSystems().length){
   try{await downloadZipPdf(reportName);return;}
   catch{window.showProfilXPdfStatus('Çizim ve ölçü raporu hazırlanıyor…',true);}
  }
  const titles={proposal:'OptiProfil Montaj Önizlemesi',quote:'OptiProfil Fiyat Teklifi',glass:'OptiProfil Cam Siparişi',parts:'OptiProfil İmalat ve Kesim Planı'};
  const root=$('studioPrint');root.replaceChildren();
  el('h1',titles[type],root);el('h2',reportName,root);
  if(project.customer.trim())el('p','Müşteri · '+project.customer,root);
  const label=drawingSystemLabel();
  el('p',label+(!project.accessoryOnly&&project.series?' · '+project.series:'')+' · '+sizeCaption()+' '+projectSize(),root);
  if(!project.accessoryOnly&&!isScreen(project.system))el('p',baseSummary(),root);
  if(!project.accessoryOnly)drawFrameTable(root);
  if(type!=='parts')appendPanelSchedule(root,project,panels());
  if(type==='quote'||type==='proposal'){
   if(sceneSystems().length)table(root,['Sistem','En × boy (mm)','X / Y / Z (mm)','Dönüş (°)'],
    sceneSystems().map(item=>[item.name,fmt(item.width)+' × '+fmt(item.height),
     [item.pose.x,item.pose.y,item.pose.z].map(fmt).join(' / '),fmt(item.pose.angle)]));
   if(project.profilePlacements.length)table(root,['3B profil','Yön','Boy (mm)','Soldan / alttan / derinlik (mm)'],
    project.profilePlacements.map(item=>[item.name,({vertical:'Dikey',horizontal:'Yatay',depth:'Derinlik'})[item.axis],item.length,
     [item.x,item.y,item.z].map(fmt).join(' / ')]));
   renderPreviews(true);
   const shot=el('img',null,root);shot.alt='Montaj önizlemesi';
   shot.src=jpg(image&&project.corners.length===4?$('studioPhotoCanvas'):$('studioModel'));
   if(shot.decode)await shot.decode();
   if(project.layers.length)table(root,['Çizim','Marka, ölçü ve malzeme'],
    project.layers.map(layer=>[accessoryName(layer),accessorySummary(layer)]));
   if(type==='quote'){
    printQuote(root,quoteData(true));
    if(!project.accessoryOnly){
     for(const line of baseMaterialDescriptions(30))el('p',line,root);
     if(project.glass.length)glassTable(root,docRows('glass'));
    }
   }
  }else{
   if(type==='glass'&&!project.accessoryOnly&&isScreen(project.system)&&project.screenMesh&&!validScreenMesh())
    throw Error('Sineklik ölçüleri veya payları değişti. Kasa ve tül hesabını yeniden yapın.');
   el('p','Ölçü kaynağı · '+(project.source||'Girilen dış / net ölçüler'),root);
   const approved=approvalState();
   el('p',approved?.status==='approved'?'Müşteri onayı · '+new Date(approved.decidedAt*1000).toLocaleString('tr-TR'):'Müşteri onayı · Bu sürüm için kayıt yok',root);
   if(type==='parts')await renderManufacturingReport(root);
   else if(!project.accessoryOnly){
    el('h2','Cam siparişi',root);glassTable(root,docRows('glass'));
   }
  }
  if(window.ProfilX?.saveOperation)window.ProfilX.saveOperation('project',reportName,JSON.stringify(project));
  document.body.classList.add('studio-print');
  window.printProfilXReport(titles[type]);
 }
 function request(action, data) {
  if(!window.ProfilX?.projectRequest){
   return fetch('/api/project-share',{method:'POST',credentials:'same-origin',
    headers:{'Content-Type':'application/json'},body:JSON.stringify({action,...data})})
    .then(async response=>{if(!response.ok)throw Error(await failure(response.status));return response.json();});
  }
  return new Promise((resolve,reject)=>{
   const id=String(++requestId);
   const timer=setTimeout(()=>{requests.delete(id);reject(Error('Sunucudan yanıt alınamadı.'));},100000);
   requests.set(id,(value, error)=>{clearTimeout(timer);if(error)reject(Error(error));else resolve(value);});
   window.ProfilX.projectRequest(id,JSON.stringify({action,...data}));
  });
 }
 function failure(code) {
  return ({401:'OptiProfil hesabınızla giriş yapın.',403:'Hesap doğrulanamadı.',404:'Bağlantı bulunamadı veya süresi doldu.',
   413:'Önizleme veya video dosyası çok büyük.',429:'Çok sık bağlantı oluşturuldu. Bir süre sonra tekrar deneyin.',
   507:'Aktif bağlantı kotası doldu.'})[code]||'Proje bağlantısı hazırlanamadı.';
 }
 function response(id,value,error){
  const callback=requests.get(id);
  if(callback){requests.delete(id);callback(value,error);}
 }
 function customerVideoMime(){
  if(typeof MediaRecorder==='undefined'||!HTMLCanvasElement.prototype.captureStream)return '';
  return ['video/mp4;codecs=avc1.42001E','video/mp4','video/webm;codecs=vp8','video/webm']
   .find(type=>typeof MediaRecorder.isTypeSupported==='function'&&MediaRecorder.isTypeSupported(type))||'';
 }
 function modelVideo(owner,key){
  const mimeType=customerVideoMime();
  if(!mimeType)throw Error('Bu cihaz paylaşılabilir video kaydedemiyor. Güncel tarayıcı veya Android WebView ile deneyin.');
  const canvas=document.createElement('canvas');canvas.width=720;canvas.height=432;
  const plan=videoMotion(true),duration=sequenceDuration(plan,8500,11600);
  const scene={open:{},blind:{},tilt:{},layers:{}};
  const startAngle=-.52;
  function draw(t){
   cycleState(t,plan,scene);
   renderModel(canvas,scene,{pitch:defaultPitch,angle:startAngle+t*Math.PI*2,backdrop:false});
  }
  draw(0);
  const stream=canvas.captureStream(22);
  let recorder;
  try{recorder=new MediaRecorder(stream,{mimeType,videoBitsPerSecond:Math.min(1200000,Math.floor(15300000000/duration))});}
  catch(error){stream.getTracks().forEach(track=>track.stop());throw Error('3B video kaydedicisi açılamadı.');}
  return new Promise((resolve,reject)=>{
   const chunks=[],started=performance.now();
   let frame=0,timeout=0,finished=false;
   const clean=()=>{
    clearTimeout(frame);clearTimeout(timeout);stream.getTracks().forEach(track=>track.stop());
   };
   const fail=message=>{
    if(finished)return;
    finished=true;clean();
    if(recorder.state!=='inactive')recorder.stop();
    reject(Error(message));
   };
   const tick=()=>{
    if(owner!==project||fingerprint()!==key||studioStep!==3||document.body.dataset.route!=='project'){
     fail('Proje değişti. Videoyu yeniden oluşturun.');return;
    }
    try{
     const part=Math.min(1,(performance.now()-started)/duration);
     draw(part);
     if(part<1)frame=setTimeout(tick,34);else recorder.stop();
    }catch(error){fail(error.message||'3B video çizilemedi.');}
   };
   recorder.ondataavailable=event=>{if(event.data?.size)chunks.push(event.data);};
   recorder.onerror=()=>fail('3B video oluşturulamadı.');
   recorder.onstop=()=>{
    if(finished)return;
    finished=true;clean();
    const mime=(recorder.mimeType||mimeType).split(';')[0];
    const blob=new Blob(chunks,{type:mime});
    if(!blob.size||blob.size>3*1024*1024||!['video/mp4','video/webm'].includes(mime)){
     reject(Error('Paylaşılacak 3B video oluşmadı veya boyut sınırını aştı.'));return;
    }
    const reader=new FileReader();
    reader.onload=()=>resolve({mime,data:String(reader.result).split(',')[1]});
    reader.onerror=()=>reject(Error('3B video dosyası okunamadı.'));
    reader.readAsDataURL(blob);
   };
   try{recorder.start();timeout=setTimeout(()=>fail('3B video kaydı zamanında tamamlanmadı.'),duration+5000);tick();}
   catch(error){fail('3B video kaydı başlatılamadı.');}
  });
 }
 async function publish(){
  if(publishing)throw Error('Müşteri bağlantısı hazırlanıyor.');
  publishing=true;
  try{return await publishProject();}
  finally{publishing=false;}
 }
 async function publishProject(){
  dims();
  if(!project.name.trim())throw Error('Proje / klasör adı girin.');
  const key=fingerprint(), dateProject=project;
  renderPreviews(true);
  let cover=$('studioModel');
  if($('studioUsePhoto').checked&&image&&project.corners.length===4){
   cover=document.createElement('canvas');
   cover.width=$('studioPhotoCanvas').width;cover.height=$('studioPhotoCanvas').height;
   drawPhotoInto(cover,motion,false);
  }
  if(cover===$('studioModel')&&moveSystem){
   cover=document.createElement('canvas');
   cover.width=$('studioModel').width;cover.height=$('studioModel').height;
   renderModel(cover);
  }
  const preview=jpg(cover,700,.72).split(',')[1];
  const bounds=projectBounds(), quote=quoteData(false);
  const descriptions=(project.accessoryOnly?[]:[baseSummary(),...baseMaterialDescriptions()]).concat(
   project.layers.map(layer=>accessoryName(layer)+' · '+accessorySummary(layer)),
   (project.sceneSystems||[]).map(item=>sceneName(item.id)+' · '+fmt(item.width)+' × '+fmt(item.height)+' mm · 3B yerleşim'));
  if(!project.accessoryOnly&&project.glass.length){
   const series=summarizeGlass(docRows('glass'));
   descriptions.push(...series.slice(0,48).map(row=>('Cam · '+row[0]+' × '+row[1]+' mm · '+row.slice(3).join(' · ')+' · '+row[2]+' adet').slice(0,500)));
   if(series.length>48)descriptions.push('Diğer cam kombinasyonları imalat PDF’sinde yer alır.');
  }
  let model=null,video=null;
  if($('studioPublishModel').checked){
   status('Müşteri için döndürülebilir 3B model hazırlanıyor…');
   const capabilities=await request('identity',{});
   if(!capabilities.interactiveModel)throw Error('Paylaşım sunucusunda döndürülebilir model henüz etkin değil. Görsel veya video bağlantısı için 3B model seçeneğini kapatın.');
   if(project!==dateProject||fingerprint()!==key||studioStep!==3)throw Error('Proje değişti. Bağlantıyı yeniden oluşturun.');
   model=glb(true);
  }
  if($('studioPublishVideo').checked){
   status('Müşteri için 3B video oluşturuluyor…');
   video=await modelVideo(dateProject,key);
   if(project!==dateProject||fingerprint()!==key||studioStep!==3)throw Error('Proje değişti. Bağlantıyı yeniden oluşturun.');
   status('3B video müşteri bağlantısına yükleniyor…');
  }
  const result=await request('publish',{
   title:project.name.trim(),system:drawingSystemLabel(),
   width:bounds.w*1000,height:bounds.h*1000,depth:!project.accessoryOnly&&roofs.has(project.system)?bounds.d*1000:null,
   preview,description:descriptions.map(line=>line.slice(0,500)),quote,video,model
  });
  if(project!==dateProject||fingerprint()!==key){await request('revoke',{token:result.token});throw Error('Proje değişti. Bağlantıyı tekrar oluşturun.');}
  // Keep the content fingerprint separate from the mutable approval status.
  project.approval={...result,fingerprint:key,previewRevision:previewRevision()};
  await save();
  try{
   const snapshot=JSON.parse(key);
   // The installation photo is only needed by the presentation preview.
   snapshot.photo='';snapshot.corners=[];
   const stored=await request('feedback',{operation:'save-production',token:result.token,snapshot:JSON.stringify(snapshot)});
   if(!stored.ok)throw Error('İmalat çizimi saklanamadı.');
  }catch(error){
   refresh();
   status('Bağlantı hazır. İmalat için bu cihazdaki proje kaydı kullanılacak.');
   return approvalState();
  }
  if(project!==dateProject||fingerprint()!==key)throw Error('Proje değişti. Bağlantıyı yeniden oluşturun.');
  refresh();status(result.hasModel?'Döndürülebilir 3B müşteri bağlantısı hazır.':result.hasVideo?'3B videolu müşteri bağlantısı hazır.':'Müşteri bağlantısı hazır.');
  return approvalState();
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
 function renderCustomerChoices(){
  const select=$('studioCustomerSelect'),selected=project.customerId;
  select.replaceChildren();el('option','Müşteri seçin',select).value='';
  if(selected&&!customerChoices.has(selected))el('option',project.customer||'Seçili müşteri',select).value=selected;
  for(const customer of customerChoices.values()){
   const name=[customer.firstName,customer.lastName].filter(Boolean).join(' ');
   el('option',name+(customer.phone?' · '+customer.phone:' · telefon eksik'),select).value=customer.id;
  }
  select.value=selected;
 }
 async function refreshCustomerChoices(){
  const ticket=++customerTicket,owner=project,search=$('studioCustomerSearch').value.trim();
  const notice=$('studioCustomerPickerStatus');
  notice.textContent='Müşteriler yükleniyor…';
  try{
   const data=await ProfilXCustomers.findCustomers(search);
   if(ticket!==customerTicket||owner!==project||studioStep!==3)return;
   customerChoices=new Map(data.customers.map(customer=>[customer.id,customer]));
   renderCustomerChoices();
   notice.textContent=data.more?'İlk 30 kayıt gösteriliyor. Diğer müşteriler için ad veya telefonla arayın.':
    data.customers.length?'':'Aramaya uygun müşteri yok. Önce Müşterilerimiz bölümüne müşteri ekleyebilirsiniz.';
  }catch(error){
   if(ticket===customerTicket&&owner===project&&studioStep===3)notice.textContent=error.message;
  }
 }
 function chooseCustomer(){
  const value=$('studioCustomerSelect').value, customer=customerChoices.get(value);
  project.customerId=value;
  if(customer){
   project.customer=[customer.firstName,customer.lastName].filter(Boolean).join(' ');
   $('studioCustomer').value=project.customer;
  }
  whatsAppPrepared=null;refresh();
 }
 async function shareCustomerWhatsApp(){
  const id=project.customerId;
  if(!id)throw Error('Önce Müşterilerimiz listesinden alıcıyı seçin.');
  if(!project.name.trim())throw Error('Proje / klasör adı girin.');
  const quote=quoteData(false), owner=project, key=fingerprint();
  const useNative=Boolean(window.ProfilX?.openCustomerQuoteWhatsApp);
  const current=approvalState();
  const needsVideo=$('studioPublishVideo').checked;
  const needsModel=$('studioPublishModel').checked;
  const reusable=current&&(!(needsVideo||needsModel)||current.previewRevision===previewRevision())
   &&(!needsVideo||current.hasVideo)&&(!needsModel||current.hasModel)?current:null;
  const tab=useNative||!reusable?null:window.open('about:blank','_blank');
  if(tab)tab.opener=null;
  try{
   const customer=await ProfilXCustomers.getCustomer(id);
   if(owner!==project||studioStep!==3||project.customerId!==id||fingerprint()!==key)
    throw Error('Proje veya müşteri değişti. Paylaşımı yeniden başlatın.');
   if(!/^\+[1-9][0-9]{7,14}$/.test(customer.phone||''))
    throw Error('Seçilen müşterinin WhatsApp için kayıtlı bir telefon numarası yok.');
   const item=(reusable&&approvalState()===reusable?reusable:null)||await publish();
   if(!item||owner!==project||project.customerId!==id||studioStep!==3||fingerprint()!==key)
    throw Error('Onay bağlantısı hazır değil. Paylaşımı yeniden başlatın.');
   const details=quote?'\nKDV dahil teklif toplamı: '+currency(ProfilXFabrication.totals(quote.lines,quote.rate,quote.included).total,quote.currency)+'.':'';
   const message='Merhaba '+customer.firstName+',\n'+project.name.trim()+' projenizin montaj önizlemesi ve onay bağlantısı:'+details+'\n'+item.url;
   const digits=customer.phone.slice(1),url='https://wa.me/'+digits+'?text='+encodeURIComponent(message);
   whatsAppPrepared={approval:item.token,recipient:id};
   const link=$('studioWhatsAppLink');link.href=url;
   link.onclick=useNative?event=>{event.preventDefault();window.ProfilX.openCustomerQuoteWhatsApp(digits,message);}:null;
   refresh();
   if(useNative)window.ProfilX.openCustomerQuoteWhatsApp(digits,message);
   else if(tab)tab.location.replace(url);
   status(tab||useNative?'WhatsApp mesajı hazır. Sohbetten gönderebilirsiniz.':'Hazır mesajı WhatsApp’ta açmak için bağlantıya dokunun.');
  }catch(error){
   if(tab&&!tab.closed)tab.close();
   throw error;
  }
 }
 function share(){
  const item=approvalState();
  if(!item)return;
  if(window.ProfilX?.shareStudioLink)window.ProfilX.shareStudioLink(item.url);
  else if(navigator.share)navigator.share({title:project.name,url:item.url}).catch(()=>{});
  else if(navigator.clipboard)navigator.clipboard.writeText(item.url).then(()=>status('Bağlantı kopyalandı.'));
  else $('studioApprovalLink').select();
 }
 function glb(forShare=false){
  const bounds=projectBounds(), layout=forShare||hasSceneLayout(), groups=new Map(), chunks=[], bufferViews=[], accessors=[], primitives=[], materials=[];
  const setup=(color,alpha)=>{
   const rgb=[1,3,5].map(index=>parseInt(color.slice(index,index+2),16)/255);
   return [...rgb,alpha];
  };
  for(const assembly of sceneAssemblies()){
   const {model}=assembly, finish=glassFinish(model);
   const basic=[setup(model.color,1),[...finish.rgb,finish.alpha],[.89,.88,.83,1],[.36,.42,.41,.63]];
   const transform=sceneTransform(assembly);
   const height=assembly.bounds.h;
   const isMain=assembly.id==='main';
   const plays=forShare&&model.system==='tam'&&(!isMain||!project.accessoryOnly&&panels()[0]?.motion==='down');
   const driver=plays?ProfilXVertiflexTwin.travel(height,0):0;
   const duration=plays?ProfilXVertiflexTwin.motorDuration(driver,true):0;
   for(const box of assembly.geometry({})){
    const rgba=box.color?setup(box.color,box.cloth ? .63 : 1):basic[box.material];
    const travel=plays&&(box.panel===1||box.panel===2)?ProfilXVertiflexTwin.travel(height,box.panel-1,true):0;
    const sashMotion=travel>0?{travel,driver,duration}:null;
    const key=JSON.stringify([rgba,sashMotion]);
    if(!groups.has(key))groups.set(key,{rgba,sashMotion,boxes:[]});
    const points=vertices(box);
    groups.get(key).boxes.push({faces:box.faces,points:layout?points.map(transform):points});
   }
  }
  let size=0;
  const view=(array,target)=>{
   const bytes=new Uint8Array(array.buffer);
   const slot=bufferViews.push({buffer:0,byteOffset:size,byteLength:bytes.length,target})-1;
   chunks.push({at:size,bytes});size=(size+bytes.length+3)&~3;
   return slot;
  };
  for(const {rgba,sashMotion,boxes:parts} of groups.values()){
   const coords=[],indices=[],min=[Infinity,Infinity,Infinity],max=[-Infinity,-Infinity,-Infinity];
   for(const box of parts){
    const offset=coords.length/3;
    for(const [x,y,z] of box.points){
     const point=[x-bounds.x-bounds.w/2,y-bounds.y,layout?-z:z-bounds.d/2];
     for(let axis=0;axis<3;axis++){min[axis]=Math.min(min[axis],point[axis]);max[axis]=Math.max(max[axis],point[axis]);}
     coords.push(...point);
    }
    for(const face of box.faces||faces)for(let i=1;i<face.length-1;i++)
     indices.push(offset+face[0],offset+face[i],offset+face[i+1]);
   }
   const position=accessors.push({bufferView:view(new Float32Array(coords),34962),componentType:5126,count:coords.length/3,type:'VEC3',min,max})-1;
   const wide=coords.length/3>65536;
   const indexData=wide?new Uint32Array(indices):new Uint16Array(indices);
   const index=accessors.push({bufferView:view(indexData,34963),componentType:wide?5125:5123,count:indices.length,type:'SCALAR'})-1;
   const material=materials.push({doubleSided:true,alphaMode:rgba[3]<1?'BLEND':'OPAQUE',
    pbrMetallicRoughness:{baseColorFactor:rgba,metallicFactor:0,roughnessFactor:.64}})-1;
   const primitive={attributes:{POSITION:position},indices:index,material};
   if(sashMotion)primitive.extras={profilxSashMotion:sashMotion};
   primitives.push(primitive);
  }
  if(!size)throw Error('Önce görünür bir 3B model oluşturun.');
  const config={asset:{version:'2.0'},scene:0,scenes:[{nodes:[0]}],nodes:[{mesh:0}],meshes:[{primitives}],
   materials,buffers:[{byteLength:size}],bufferViews,accessors};
  const json=new TextEncoder().encode(JSON.stringify(config)),jsonBytes=(json.length+3)&~3;
  const length=28+jsonBytes+size;
  if(length>(forShare?2*1024*1024:720*1024))throw Error(
   (forShare?'Müşteri bağlantısı':'AR')+' için model çok büyük. Panel veya ek sistem sayısını azaltın.');
  const out=new Uint8Array(length),data=new DataView(out.buffer);
  for(const [offset,value] of [[0,0x46546c67],[4,2],[8,length],[12,jsonBytes],[16,0x4e4f534a],[20+jsonBytes,size],[24+jsonBytes,0x004e4942]])
   data.setUint32(offset,value,true);
  out.fill(32,20,20+jsonBytes);out.set(json,20);
  for(const chunk of chunks)out.set(chunk.bytes,28+jsonBytes+chunk.at);
  let encoded='';for(let offset=0;offset<out.length;offset+=8192)encoded+=String.fromCharCode(...out.subarray(offset,offset+8192));
  return btoa(encoded);
 }
 function arResult(mode){
  if(mode==='ar')status('Model AR’ye gönderildi.');
  else if(mode==='3d')status('Model Google 3B görüntüleyicide açıldı. AR seçeneği cihaz desteğine bağlıdır.');
  else status('Bu cihazda AR görüntüleyici açılamadı. Kamerada göster ile modeli ekranda elle yerleştirebilirsiniz.');
 }
 async function ar(){
  const native=window.ProfilX?.openStudioAr;
  if(!native&&!/Android/i.test(navigator.userAgent)){
   arResult('unavailable');return;
  }
  status('AR için 3B model hazırlanıyor…');
  const result=await request('model',{model:glb()});
  if(studioStep!==2)return;
  if(native){window.ProfilX.openStudioAr(result.url);return;}
  const file=new URL(result.url);
  const fallback='https://arvr.google.com/scene-viewer?file='+encodeURIComponent(file.href);
  const link=$('studioArLaunch');
  link.href='intent://arvr.google.com/scene-viewer/1.0?file='+encodeURIComponent(file.href)+
   '&mode=ar_preferred&enable_vertical_placement=true#Intent;scheme=https;package=com.google.android.googlequicksearchbox;'+
   'action=android.intent.action.VIEW;S.browser_fallback_url='+encodeURIComponent(fallback)+';end;';
  link.hidden=false;status('Model hazır. AR uygulamasını aç düğmesine dokunun.');
 }
 function summarizeGlass(data){
  const totals=new Map();
  for(const [name,w,h,qty,color,unit,combo,blind] of data){
   const key=[w,h,color,unit,combo,blind,w==='Şekilli'?name:''],hash=JSON.stringify(key),row=totals.get(hash);
   if(row)row[2]+=qty;
   else totals.set(hash,[w,h,qty,color,unit,combo,blind]);
  }
  return [...totals.values()];
 }
 function glassTable(parent,data){
  table(parent,['Cam tipi / işaret','Net en (mm)','Net boy (mm)','Adet','Cam rengi','Yapı','Kombinasyon','Jaluzi'],data);
  el('h3','Kombinasyon bazında toplam',parent);
  table(parent,['Net en (mm)','Net boy (mm)','Adet','Cam rengi','Yapı','Kombinasyon','Jaluzi'],summarizeGlass(data));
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
  const linked=Boolean(project.drawingName),recipe=ProfilXSystemCatalog.model(project);
  for(const key of ['system','series','width','height','depth','panels','supports','layoutRows']){
   const field=$(fields[key]);
   if(field.tagName==='SELECT')field.disabled=linked;
   else field.readOnly=linked||(key==='panels'&&(isLinked()||Boolean(recipe?.cut)))||(key==='layoutRows'&&Boolean(recipe?.cut));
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
 async function accessoryOptions(){
  const select=$('studioSavedAccessory'),old=select.value;
  const entries=[];
  if(window.ProfilX?.studioDrawingOptions){
   for(const option of await nativeDrawing('studioDrawingOptions'))if(option.accessory)entries.push(option);
  }else{
   const prefix=await webProjectPrefix();
   for(const key of Object.keys(localStorage).filter(key=>key.startsWith(prefix)&&!key.startsWith(prefix+'drawing:'))){
    const saved=JSON.parse(localStorage.getItem(key)||'null');
    for(const layer of saved?.layers||[])entries.push({id:key+'|'+layer.id,name:saved.name+' · '+accessoryName(layer),layer});
   }
  }
  savedAccessoryOptions=entries;
  select.replaceChildren();el('option','Kayıtlı çizim seçin',select).value='';
  for(const entry of entries)el('option',entry.name,select).value=entry.id;
  if(entries.some(entry=>entry.id===old))select.value=old;
 }
 async function importAccessory(){
  const entry=savedAccessoryOptions.find(option=>option.id===$('studioSavedAccessory').value);
  if(!entry)throw Error('Önce kayıtlı bir sineklik veya ZIP perde seçin.');
  const owner=project;
  const layer=entry.layer||(await nativeDrawing('studioDrawingImport',[entry.id])).layer;
  if(project!==owner)return;
  if(!ProfilXFabrication.get(layer?.catalog))throw Error('Bu çizimin katalog kaydı okunamadı.');
  addLayer(layer.kind,layer);
  status('Kayıtlı çizim projeye eklendi.');
 }
 async function drawingOptions(){
  const select=$('studioDrawing'),selected=select.value;
  const options=[];
  if(window.ProfilX?.studioDrawingOptions)options.push(...(await nativeDrawing('studioDrawingOptions')).filter(option=>!option.accessory));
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
  $('studioDrawFromSaved').disabled=!options.length;
  const sceneSelect=$('studioSceneDrawing');
  sceneSelect.replaceChildren(...Array.from(select.options,option=>option.cloneNode(true)));
  $('studioAddSceneDrawing').disabled=!options.length;
 }
 function drawingData(record){
  if(!record.drawingMode)return record;
  const {drawingMode,snapshot,name}=record;
  if(drawingMode!=='draw')return Workshop.projectDrawing(drawingMode,snapshot,name);
  const fields=snapshot.fields||{};
  return {name,system:'composite',drawingName:name,width:Number(fields.drawW),height:Number(fields.drawH),
   panels:1,parts:[],glass:[],source:name,claddingColor:fields.color,drawingWarning:'Kompozit çiziminde cam siparişi ölçüsü bulunmuyor.'};
 }
 async function savedDrawing(id){
  let record;
  if(window.ProfilX?.studioDrawingImport){
   const owner=project;
   record=await nativeDrawing('studioDrawingImport',[id]);
   if(record?.dealerDrawing){
    if(project===owner)dealerVerified=true;
    record=record.dealerDrawing;
   }
  }else if(id.startsWith('draft:')){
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
  return record;
 }
 async function openSavedDrawingEditor(){
  const id=$('studioDrawing').value;
  if(!id)throw Error('Önce kayıtlı bir çizim seçin.');
  const active=project,record=await savedDrawing(id);
  if(project!==active)return;
  window.openProfilXDrawing(record.drawingMode||record.system,record.snapshot);
 }
 function importedFaces(data,color,glassColor){
  if(data.system!=='folding')return [];
  let angle=0,x=0,z=0;
  return data.frames?.slice(0,sceneMaxSystems+1).flatMap((face,i,frames)=>{
   angle+=i?face.turn:0;
   const rad=angle*Math.PI/180,c=Math.cos(rad),s=Math.sin(rad);
   const halfDepth=ProfilXMontage.previewDepth(data.system,data)*500;
   const pose={x:x+face.width*(c-1)/2-halfDepth*s,y:0,z:z+face.width*s/2+halfDepth*(c-1),angle:-angle%360};
   x+=face.width*c;z+=face.width*s;
   if(!i)return [];
   const item={id:newId(),name:face.name+' · '+systems[data.system],system:data.system,pose,series:data.series||'',
    width:face.width,height:face.height,depth:100,panels:face.columns,panelSetup:face.panelSetup,color,glassColor,productionSource:data.productionSource};
   return validSceneSystem(item)?[item]:[];
  })||[];
 }
 async function importDrawing(){
  const id=$('studioDrawing').value;
  if(!id)throw Error('Aktarılacak kayıtlı çizimi seçin.');
  if((project.parts.length||project.glass.length)&&!window.confirm('Bu projedeki mevcut profil ve cam listeleri seçilen çizimin listeleriyle değiştirilsin mi?'))return;
  const active=project,record=await savedDrawing(id);
  if(project!==active)return;
  const data=drawingData(record);
  if(!await authorizeDesign(data,active)||project!==active)return;
  number(data.width,'Çizim eni',100,100000);
  number(data.height,'Çizim boyu',100,100000);
  const keep={id:project.id,name:project.name.trim()||data.name,customer:project.customer.trim()||data.customer||'',customerId:project.customerId,
   glassColor:project.glassColor,photo:project.photo,corners:[],approval:project.approval};
  const color=/^#[0-9a-f]{6}$/i.test(data.color||'')?data.color:project.color;
  const faces=importedFaces(data,color,project.glassColor);
  const linkedFaces=sceneSystems().filter(item=>!item.drawingFace);
  project={...project,...data,...keep,color,frames:data.frames||[],parts:data.parts||[],glass:data.glass||[],
   sceneSystems:[...linkedFaces,...faces.slice(0,sceneMaxSystems-linkedFaces.length).map(item=>({...item,drawingFace:true}))],
   drawingName:data.drawingName||data.name,drawingWarning:data.drawingWarning||'',panelSetup:data.panelSetup||{},
   layoutRows:data.frames?.[0]?.rows||1,glassUnit:(data.system==='tam'||/AB40T|ısıcam/i.test(data.series||''))?'insulated':project.glassUnit};
  project.screenMesh=null;
  resetMotion();
  renderState();dims();
  status(project.glass.length?'Çizim ölçüleri ve '+project.glass.length+' cam satırı aktarıldı.':'Çizim ölçüleri aktarıldı.');
 }
 function panels(){return project.accessoryOnly?[]:ProfilXMontage.panels(project,dims());}
 function resetMotion(){
  cancelPlayback();
  motion={open:{},blind:{},tilt:{},layers:{}};
 }
 function renderDrawingSettings(step){
  const fieldsBox=$('studioDrawingFields');
  const available=step===2&&project.configuredDrawing;
  $('studioDrawingWorkbench').hidden=!available;
  (available?$('studioDrawingModelTop'):$('studioModelStageHome')).append($('studioModelStage'));
  const inAccessory=available&&project.accessoryOnly;
  (inAccessory?$('studioDrawingAccessorySettings'):$('studioLayerEditorHome')).append($('studioLayerEditor'));
  fieldsBox.replaceChildren();
  if(!available||inAccessory)return;
  const dimensions=[['width','Dış en (mm)'],['height','Dış boy (mm)']];
  if(roofs.has(project.system))dimensions.push(['depth','Açılım (mm)'],['supports','Modül sayısı']);
  if(!isLinked()&&!ProfilXSystemCatalog.model(project)?.cut)dimensions.push(['panels',roofs.has(project.system)?'Panel / lamel sayısı':isScreen(project.system)?'Kanat / bölüm sayısı':'Panel sayısı']);
  function apply(key,value){
   const field=$(fields[key]);field.value=value;field.dispatchEvent(new Event('input'));
  }
  for(const [key,label] of dimensions){
   const input=control(fieldsBox,label,project[key],()=>{},null,'number');
   input.oninput=null;
   input.onchange=()=>apply(key,input.value);
  }
  control(fieldsBox,'Profil rengi',project.color,value=>apply('color',value),null,'color');
  if(ProfilXMontage.glaze(project.system))control(fieldsBox,'Cam rengi',project.glassColor,value=>apply('glassColor',value),
   [...Object.entries(glazing).map(([key,finish])=>[key,finish.name]),...(project.glassColor==='custom'?[['custom','Özel renk']]:[])]);
  const options=el('button','Panel ve açılım ayarları',fieldsBox);options.type='button';
  options.onclick=()=>perform(()=>setStep(1));
 }

 function setStep(step,validate=true){
  if(validate&&step>0){
   dims();
   for(const layer of visibleLayers()){
    number(layer.width,accessoryName(layer)+' eni',100,10000);
    number(layer.height,accessoryName(layer)+' boyu',100,10000);
    number(layer.x,accessoryName(layer)+' yatay konumu',-50000,50000);
    number(layer.y,accessoryName(layer)+' düşey konumu',-50000,50000);
    number(layer.z??0,accessoryName(layer)+' derinlik konumu',layer.kind==='zip'&&!project.accessoryOnly?0:-50000,50000);
   }
  }
  if(studioStep===2&&step!==2){leave();$('studioArLaunch').hidden=true;}
  if(studioStep===3&&step!==3){customerTicket++;clearTimeout(customerTimer);}
  studioStep=step;
  renderDrawingSettings(step);
  for(const page of document.querySelectorAll('[data-studio-page]'))page.hidden=Number(page.dataset.studioPage)!==step;
  for(const button of document.querySelectorAll('[data-studio-step]')){
   if(Number(button.dataset.studioStep)===step)button.setAttribute('aria-current','step');
   else button.removeAttribute('aria-current');
  }
  $('studioPrevious').hidden=step===0;$('studioNext').hidden=step===4;
  if(step===1){renderPanelSetup();renderLayerPlacement();}
  if(step===2){
   renderSceneEditor();renderPanelControls();renderLayerMotion();renderSequence();renderPlacement();renderPreviews();
   draftActive=true;flushDraft();
  }
  if(step===3){renderQuote();renderCustomerChoices();refreshCustomerChoices();}
  $('studioProductionPdf').textContent=zipOnly()&&!sceneSystems().length?'ZIP perde PDF indir':'İmalat raporu PDF al';
  if(step===4){
   renderCatalogProduction();
   renderCutTargets();
   $('studioProductionNotice').textContent='PDF, her kasanın dış ölçüsünü ve çizimini içerir. Net kesimler hazırsa çubuk planı da eklenir.';
   const cuts=$('studioLayerCut'), systemsReport=$('studioProductionSystems');
   cuts.replaceChildren();project.layers.forEach(layer=>appendLayerCut(cuts,layer));
   systemsReport.replaceChildren();renderProductionSystems(systemsReport);
  }
 }
 function renderPanelSetup(){
  const layout=$('studioPanelLayout'),editor=$('studioPanelEditors');
  layout.replaceChildren();editor.replaceChildren();
  const recipe=ProfilXSystemCatalog.model(project);
  $('studioRowsGroup').hidden=isVertical()||roofs.has(project.system)||Boolean(recipe?.cut);
  $('studioGlassUnit').disabled=isLinked()||isScreen(project.system)||Boolean(recipe?.cut)||['pergola','bio','composite'].includes(project.system);
  $('studioAllFixed').hidden=Boolean(recipe?.cut);
  $('studioAllBlinds').disabled=!ProfilXMontage.supportsBlind(project);
  let items;
  try{items=panels();}catch(error){$('studioPanelSummary').textContent=error.message;return;}
  const active=items.filter(item=>item.motion!=='fixed').length,blinds=items.filter(item=>item.blind).length;
  const handles=ProfilXMontage.handles(project,items);
  $('studioPanelSummary').textContent=items.length+' panel · '+active+' hareketli · '+(items.length-active)+' sabit · '+blinds+' jaluzili';
  layout.style.setProperty('--studio-columns',Math.min(items[0]?.columns||1,8));
  if(!items.some(item=>item.id===selectedPane))selectedPane=items[0]?.id||0;
  for(const panel of items){
   const cell=el('button','P'+panel.id+' · '+ProfilXMontage.labels[panel.motion]+(panel.blind?' · Jaluzi':'')+(handles.get(panel.id)!=='none'?' · Kol':''),layout);
   cell.type='button';cell.title=panel.label;cell.setAttribute('aria-pressed',String(selectedPane===panel.id));
   cell.onclick=()=>{selectedPane=panel.id;renderPanelSetup();};
   if(panel.id!==selectedPane)continue;
   const card=el('div',null,editor);card.className='studio-panel-card';
   el('strong',panel.label,card);
   const select=el('select',null,el('label','Hareket biçimi ',card));
   for(const key of ProfilXMontage.options(project.system,project))el('option',ProfilXMontage.labels[key],select).value=key;
   select.value=panel.motion;
   select.disabled=(isLinked()&&panel.row>0)||Boolean(recipe?.cut&&!recipe.thermal);
   if(isLinked()&&panel.row===1)el('p',isTambalkon()
    ?'Kalkışta üst camın alt profili orta camın üst profilini yakalayınca orta cam da kalkar. İnişte camlar birlikte iner.'
    :'Orta cam üst panelin kenetine bağlı hareket eder.',card);
   select.onchange=()=>changePanel(panel.id,{motion:select.value});
   renderHandleChoice(card,project,panel,value=>changePanel(panel.id,{handle:value}));
   const label=el('label',null,card), input=el('input',null,label);
   input.type='checkbox';input.checked=panel.blind;input.disabled=!ProfilXMontage.supportsBlind(project);
   label.append(' Isıcam içi jaluzi');
   input.onchange=()=>changePanel(panel.id,{blind:input.checked});
  }
 }
 function renderHandleChoice(parent,model,pane,change,caption='Açma kolu'){
  if(!ProfilXMontage.hasHandle(model.system))return;
  const select=el('select',null,el('label',caption,parent));
  for(const [key,text] of Object.entries(ProfilXMontage.handleLabels))el('option',text,select).value=key;
  select.value=pane.handle;
  select.onchange=()=>perform(()=>change(select.value));
 }
 function changePanel(id,settings){
  project.panelSetup={...project.panelSetup,[id]:{...project.panelSetup[id],...settings}};
  if(!Object.hasOwn(settings,'handle'))resetMotion();
  renderPanelSetup();renderPanelControls();scheduleDraft();
 }
 function setEveryPanel(change){
  const setup={};
  for(const panel of panels())setup[panel.id]={...project.panelSetup[panel.id],...change(panel)};
  project.panelSetup=setup;
  resetMotion();renderPanelSetup();renderPanelControls();scheduleDraft();
 }
 function renderPanelControls(){
  const target=$('studioPanelControls');target.replaceChildren();
  let items;
  try{items=panels();}catch(error){return;}
  $('studioCleanOpen').disabled=items[0]?.motion==='fixed'||(motion.cleaning??0)>=1;
  $('studioCleanClose').disabled=!(motion.cleaning>0);
  const folding=project.system==='folding'?ProfilXMontage.foldingSteps(items):new Map();
  for(const panel of items){
   if(panel.motion!=='fixed'&&(!isLinked()||panel.id===1)){
    const value=folding.has(panel.id)?ProfilXMontage.foldingProgress(motion.open[panel.id]||0,folding.get(panel.id)):motion.open[panel.id]||0;
    const button=el('button',(isLinked()?'Üst ve orta camı':'P'+panel.id)+' '+(value>.5?'kapat':'aç'),target);
    button.type='button';button.title=folding.has(panel.id)?'Kendi sırası ile P'+panel.id:panel.label;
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
 function activeMechanism(){
  const item=sceneItem(selectedSystem);
  if(item)return {model:item,layers:[],panels:ProfilXMontage.panels(item,sceneDimensions(item))};
  return {model:project,layers:project.accessoryOnly?visibleLayers():[],panels:panels()};
 }
 function appendCatalogSource(parent,entry){
  if(!entry)return;
  const link=el('a','Üretici teknik föyü',parent);
  link.href=entry.source;link.target='_blank';link.rel='noopener noreferrer';
  if(window.ProfilX?.serviceManual)link.onclick=event=>{event.preventDefault();window.ProfilX.serviceManual(entry.source);};
 }
 function renderMechanism(){
  const {model,layers,panels}=activeMechanism();
  const entry=ProfilXSystemCatalog.model(model);
  const layer=layers[0];
  const system=!layer?model.system:layer.kind==='zip'?'zip':['up','down'].includes(layer.direction)?'screenRoll':'screenPleated';
  $('studioMechanismName').textContent=entry?ProfilXSystemCatalog.name(entry):layers.length?accessoryName(layers[0]):systems[system];
  $('studioMechanismHelp').textContent=ProfilXSystemCatalog.description(system===model.system?model:{system});
  const source=$('studioMechanismSource');
  source.replaceChildren();
  const manual=layer&&ProfilXFabrication.get(layer.catalog);
  appendCatalogSource(source,entry||(manual?.source?manual:model.productionSource?{source:model.productionSource}:null));
  const section=ProfilXSystemCatalog.previewProfile(model);
  if(section)el('p','Katalog ölçülü 3B kesit · Kasa derinliği '+fmt(section.depth*1000)+' mm'+
   (section.bottom?' · Alt kanat '+fmt(section.bottom*1000)+' mm':''),source);
  $('studioMotionPosition').disabled=!panels.some(panel=>panel.motion!=='fixed')&&!layers.some(layer=>layer.direction!=='fixed');
  const foldSteps=model.system==='folding'?ProfilXMontage.foldingSteps(panels):new Map();
  $('studioMotionInterior').hidden=!foldSteps.size;
  $('studioMotionPhase').hidden=!foldSteps.size;
  syncMechanismPosition(foldSteps);
 }
 function syncMechanismPosition(foldSteps){
  const phase=$('studioMotionPhase');
  const range=$('studioMotionPosition');
  const item=sceneItem(selectedSystem);
  const values=item?[motion.systems?.[item.id]||0]:project.accessoryOnly?Object.values(motion.layers):Object.values(motion.open);
  range.value=range.disabled?0:Math.round(100*Math.max(0,...values));
  range.setAttribute('aria-valuetext',range.value+' yüzde açık');
  if(!phase.hidden){
   if(!foldSteps)foldSteps=ProfilXMontage.foldingSteps(activeMechanism().panels);
   const text=foldingStatus(foldSteps,item?motion.systems?.[item.id]||0:foldingAmount(foldSteps));
   if(phase.textContent!==text)phase.textContent=text;
  }
 }
 function foldingStatus(steps,progress){
  for(const [id,step] of steps){
   if(progress>step.start&&progress<step.end)return 'P'+id+' · '+ProfilXMontage.foldingPhase(progress,step);
  }
  const parked=[...steps.values()].filter(step=>progress>=step.end).length;
  return parked?parked+' / '+steps.size+' cam parkta':'Tüm camlar kapalı';
 }
 function foldingAmount(steps){
  return motion.open[steps.keys().next().value]||0;
 }
 function seekMechanism(value){
  checkClip();
  const {model,layers,panels}=activeMechanism();
  cancelPlayback();
  if(model!==project)(motion.systems??={})[model.id]=value;
  else if(isLinked()){
   motion.cleaning=0;
   setTwinOpening(motion,value,dims().h);
  }else{
   for(const panel of panels)if(panel.motion!=='fixed')motion.open[panel.id]=value;
   for(const layer of layers)if(layer.direction!=='fixed')motion.layers[layer.id]=value;
  }
  renderPreviews();renderPanelControls();renderLayerMotion();
 }
 function renderPreviews(force=false){
  if(!force&&studioStep!==2)return;
  const detailed=!$('studioTamProfiles').hidden;
  const canvas=$('studioModel');
  $('studioModelStage').classList.toggle('studio-tam-preview',detailed);
  const [width,height]=!detailed?[900,550]:compactTambalkon.matches?[820,940]:[1240,820];
  if(canvas.width!==width){canvas.width=width;canvas.height=height;}
  renderModel(canvas);
  if(studioStep===2)syncMechanismPosition();
  if(detailKey)renderModel($('studioDetailView'),motion,{detail:detailKey,angle:detailAngle});
  renderPhoto();
  if(liveStream)renderModel($('studioLiveOverlay'),motion,{
   transparent:true,scale:Number($('studioLiveScale').value),offset:cameraOffset
  });
 }
 const ease=value=>value*value*(3-2*value);
 function updatePlaybackControl(){
  const button=$('studioMotionPause');
  button.disabled=!motionFrame||playbackLocked;
  button.textContent=playbackPaused?'Devam et':'Duraklat';
 }
 function cancelPlayback(){
  if(motionFrame)cancelAnimationFrame(motionFrame);
  motionFrame=0;playbackPaused=false;playbackLocked=false;
  updatePlaybackControl();
 }
 function animate(duration,next,done,recording=false){
  cancelPlayback();
  playbackLocked=recording;
  let previous,elapsed=0;
  const tick=now=>{
   const delta=previous===undefined?0:now-previous;
   previous=now;
   if(playbackPaused){motionFrame=requestAnimationFrame(tick);return;}
   elapsed+=delta*(recording?1:playbackRate);
   const amount=Math.min(1,elapsed/Math.max(1,duration));
   next(amount);
   renderPreviews();
   if(amount<1)motionFrame=requestAnimationFrame(tick);
   else{cancelPlayback();renderPanelControls();renderLayerMotion();if(done)done();}
  };
  motionFrame=requestAnimationFrame(tick);
  updatePlaybackControl();
 }
 function checkClip(){
  if(clipJob)throw Error('Video oluşturulurken panel ayarı değiştirilemez.');
 }
 function twinPanelDuration(id,fraction=1){
  return ProfilXVertiflexTwin.motorDuration(Math.abs(fraction)*ProfilXVertiflexTwin.travel(dims().h,id-1),isTambalkon());
 }
 function setTwinOpening(frame,upper,height){
  frame.open[1]=upper;
  frame.open[2]=ProfilXVertiflexTwin.linkedOpen(height,upper,isTambalkon());
  frame.open[3]=0;
 }
 function moveTwinPanels(ids,to){
  if(!ids.length)return;
  if(isTambalkon()&&motion.cleaning>0){moveCleaning(0,()=>moveTwinPanels(ids,to));return;}
  const from=motion.open[1]||0;
  if(Math.abs(to-from)<.001)return;
  const height=dims().h,duration=twinPanelDuration(1,to-from);
  animate(duration,t=>setTwinOpening(motion,from+(to-from)*ProfilXVertiflexTwin.motorProgress(t*duration,duration),height));
 }
 function moveCleaning(to,done){
  checkClip();
  if(to&&panels()[0]?.motion!=='down')throw Error('Temizlik önizlemesi için üst panelin aşağı hareketini açın.');
  const from=motion.cleaning||0, upper=motion.open[1]||0;
  const height=dims().h;
  const slide=to&&upper<1?twinPanelDuration(1,1-upper):0;
  const tilt=Math.max(1,ProfilXVertiflexTwin.cleaningDuration*Math.abs(to-from));
  animate(slide+tilt,t=>{
   const time=t*(slide+tilt);
   if(time<slide){setTwinOpening(motion,upper+(1-upper)*ProfilXVertiflexTwin.motorProgress(time,slide),height);return;}
   if(to)setTwinOpening(motion,1,height);
   motion.cleaning=from+(to-from)*Math.min(1,(time-slide)/tilt);
  },()=>{
   $('studioMeasureStatus').textContent=to?'Temizlik konumu açık.':'Camlar dik konuma döndü.';
   if(done)done();
  });
 }
 function movePanels(ids,to){
  checkClip();
  if(isLinked()){moveTwinPanels(ids,to);return;}
  if(!ids.length)return;
  if(project.system==='folding'){
   const steps=ProfilXMontage.foldingSteps(panels());
   const selected=ids.filter(id=>steps.has(id));
   if(selected.length){
    const from=foldingAmount(steps);
    const target=to?Math.max(...selected.map(id=>steps.get(id).end)):Math.min(...selected.map(id=>steps.get(id).start));
    const remaining=ids.filter(id=>!steps.has(id)).map(id=>[id,motion.open[id]||0]);
    animate(Math.max(remaining.length?2000:0,foldingTime(steps.size)*Math.abs(target-from)),t=>{
     for(const id of steps.keys())motion.open[id]=from+(target-from)*t;
     for(const [id,value] of remaining)motion.open[id]=value+(to-value)*ease(t);
    });
    return;
   }
  }
  const start=ids.map(id=>motion.open[id]||0);
  if(project.motionOrder==='custom'&&ids.length>1){
   const items=panels().filter(panel=>ids.includes(panel.id)).map(panel=>({id:panel.id,key:'panel:'+panel.id}));
   const order=ProfilXMontage.motionSequence(items,project.motionSequence).map(item=>item.id);
   if(!to)order.reverse();
   const from=new Map(ids.map((id,i)=>[id,start[i]]));
   animate(Math.min(13500,order.length*animationSpeed(project.system)),t=>order.forEach((id,i)=>{
    const part=ease(Math.max(0,Math.min(1,t*order.length-i)));
    motion.open[id]=from.get(id)+(to-from.get(id))*part;
   }));
   return;
  }
  animate(animationSpeed(project.system),t=>ids.forEach((id,i)=>{motion.open[id]=start[i]+(to-start[i])*ease(t);}));
 }
 function togglePanel(id) {
  const panel=panels().find(item=>item.id===id);
  if(!panel)return;
  if(panel.motion==='fixed'){
   $('studioMeasureStatus').textContent='P'+id+' sabit panel.';
   return;
  }
  const steps=project.system==='folding'?ProfilXMontage.foldingSteps(panels()):new Map();
  const value=steps.has(id)?ProfilXMontage.foldingProgress(foldingAmount(steps),steps.get(id)):motion.open[isLinked()?1:id]||0;
  movePanels([id],value>.5?0:1);
 }
 function setBlind(ids,tilt=false){
  checkClip();
  if(!ids.length)throw Error('Önce ısıcam içi jaluzi ekleyin.');
  const state=tilt?motion.tilt:motion.blind,defaultValue=tilt?0:1;
  const start=ids.map(id=>state[id]??defaultValue);
  const target=start.some(value=>value>.55)?0:1;
  animate(630,t=>ids.forEach((id,i)=>{state[id]=start[i]+(target-start[i])*ease(t);}));
 }
 function orderedMotion(){
  const scope=project.motionScope;
  const base=scope==='layers'?[]:panels();
  const foldSteps=project.system==='folding'?ProfilXMontage.foldingSteps(base):new Map();
  const items=base.filter(item=>!foldSteps.has(item.id)&&(item.motion!=='fixed'||item.blind)&&(!isLinked()||item.id===1))
   .map(item=>({key:'panel:'+item.id,label:isLinked()?'Üst ve orta cam':item.label+(item.motion==='fixed'?' · Jaluzi':'')}));
  if(foldSteps.size)items.unshift({key:'panel:folding',label:'Cam balkon · Kanatlar sırayla'});
  if(scope!=='base')items.push(
   ...visibleLayers().filter(layer=>layer.direction!=='fixed').map(layer=>({key:'layer:'+layer.id,label:accessoryName(layer)})),
   ...sceneSystems().filter(hasOpening).map(item=>({key:'system:'+item.id,label:item.name}))
  );
  return ProfilXMontage.motionSequence(items,project.motionSequence);
 }
 function sequenceDuration(plan,together,grouped,preview=false){
  if(plan.twinTiming)return plan.twinTiming.open*2+plan.twinTiming.hold;
  const common=plan.sceneDuration?Math.max(together,grouped,plan.sceneDuration*2.7)
   :plan.order==='custom'?Math.min(18000,Math.max(5600,3600+plan.sequence.size*1050))
   :plan.order==='together'?together:grouped;
  const foldMinimum=plan.foldDuration*(plan.order==='custom'?2.5*plan.sequence.size:plan.order==='together'?2.7:5.4);
  return Math.max(common,preview?foldMinimum:Math.min(18000,foldMinimum));
 }
 function motionSettingsChanged(){
  if(clipJob)throw Error('Video kaydı bitince hareket sırasını düzenleyebilirsiniz.');
  if(clipBlob)clearClip();
  scheduleDraft();
 }
 function renderSequence(focusKey, direction){
  const panel=$('studioSequenceEditor'),list=$('studioSequenceList');
  panel.hidden=project.motionOrder!=='custom';list.replaceChildren();
  if(panel.hidden)return;
  let items;
  try{items=orderedMotion();}catch(error){el('li',error.message,list);return;}
  if(!items.length){el('li','Bu kapsamda hareketli panel veya ek sistem yok.',list);return;}
  items.forEach((item,index)=>{
   const row=el('li',item.label,list);
   for(const [shift,caption] of [[-1,'Yukarı'],[1,'Aşağı']]){
    const next=index+shift,button=el('button',caption,row);button.type='button';
    button.setAttribute('aria-label',item.label+' · '+caption);
    button.disabled=next<0||next>=items.length;
    button.onclick=()=>perform(()=>{
     motionSettingsChanged();
     const moved=[...items];
     [moved[index],moved[next]]=[moved[next],moved[index]];
     project.motionSequence=[...moved.map(entry=>entry.key),...project.motionSequence.filter(key=>!items.some(entry=>entry.key===key))];
     renderSequence(item.key,shift);
    });
    if(item.key===focusKey&&shift===direction&&next>=0&&next<items.length)setTimeout(()=>button.focus(),0);
   }
  });
 }
 const clampScene=value=>Math.round(Math.max(-sceneLimit,Math.min(sceneLimit,value)));
 const sceneSystems=()=>project.sceneSystems||[];
 const sceneItem=id=>sceneSystems().find(item=>item.id===id);
 const scenePose=id=>id==='main'?(project.scenePose||sceneOrigin):sceneItem(id).pose;
 const connectionMap=()=>project.sceneConnections||{};
 const sceneName=id=>id==='main'?(project.accessoryOnly?'Ana aksesuar grubu':'Ana sistem · '+systems[project.system]):sceneItem(id).name;
 const hasSceneLayout=()=>sceneSystems().length>0||Boolean(project.scenePose);
 const sceneMessage=message=>{$('studioSceneStatus').textContent=message;};
 const hasOpening=model=>ProfilXMontage.panels(model,sceneDimensions(model)).some(panel=>panel.motion!=='fixed');
 function validScenePose(pose){
  return pose&&['x','y','z'].every(axis=>within(pose[axis],-sceneLimit,sceneLimit))&&within(pose.angle,-360,360);
 }
 function validSceneSystem(item){
  if(!item||typeof item.id!=='string'||!/^[0-9a-f-]{36}$/.test(item.id)||typeof item.name!=='string'||!item.name.trim()||item.name.length>70)return false;
  if(!Object.prototype.hasOwnProperty.call(systems,item.system)||!Object.prototype.hasOwnProperty.call(glazing,item.glassColor)||!/^#[0-9a-f]{6}$/i.test(item.color))return false;
  const linked=ProfilXMontage.linkedGiyotin(item.system);
  return within(item.width,linked?250:100,50000)&&within(item.height,linked?500:100,15000)
   &&within(item.depth,100,30000)&&Number.isInteger(item.panels)&&within(item.panels,1,48)
   &&Number.isInteger(item.layoutRows??1)&&within(item.layoutRows??1,1,12)&&item.panels*(item.layoutRows??1)<=144&&validScenePose(item.pose);
 }
 function sceneDimensions(item){
  return {w:item.width/1000,h:item.height/1000,
   d:ProfilXMontage.linkedGiyotin(item.system)?ProfilXVertiflexTwin.depth:roofs.has(item.system)?item.depth/1000:ProfilXMontage.previewDepth(item.system,item),
   n:ProfilXMontage.linkedGiyotin(item.system)?3:item.panels,rows:item.layoutRows||1,b:1};
 }
 function sceneAssemblies(mainOnly=false){
  const main={id:'main',model:project,pose:scenePose('main'),interior:isLinked(),bounds:projectBounds(),geometry:boxes};
  if(mainOnly)return [main];
  return [main,...sceneSystems().map(item=>{
   const dimensions=sceneDimensions(item),interior=ProfilXMontage.linkedGiyotin(item.system);
   const panels=ProfilXMontage.panels(item,dimensions);
   return {id:item.id,model:item,pose:item.pose,interior,bounds:{...dimensions,x:0,y:0},geometry:frame=>{
    const amount=frame.systems?.[item.id]||0;
    const open=Object.fromEntries(panels.map(panel=>[panel.id,amount]));
    if(interior)open[2]=ProfilXVertiflexTwin.linkedOpen(dimensions.h,amount,item.system==='tam');
    return ProfilXMontage.geometry(item,dimensions,{open});
   }};
  })];
 }
 function sceneTransform({pose,interior,bounds:{x,y,w,d}}){
  const angle=pose.angle*Math.PI/180,c=Math.cos(angle),s=Math.sin(angle);
  const cx=x+w/2,cz=d/2,tx=pose.x/1000,ty=pose.y/1000,tz=pose.z/1000;
  return ([px,py,pz])=>{
   const u=px-cx,v=(interior?d-pz:pz)-cz;
   return [cx+c*u+s*v+tx,py+ty,cz-s*u+c*v+tz];
  };
 }
 function sceneBox(assembly,includeGeometry=false,angle=0){
  const {x,y,w,h,d}=assembly.bounds;
  const transform=sceneTransform(assembly);
  const points=vertices({x,y,z:0,a:w,c:h,e:d});
  if(includeGeometry)for(const box of assembly.geometry({})){
   if(box.layer||box.profile)points.push(...vertices(box));
  }
  const min=[Infinity,Infinity,Infinity],max=[-Infinity,-Infinity,-Infinity];
  const c=Math.cos(angle),s=Math.sin(angle);
  for(const point of points){
   const [x,y,z]=transform(point);
   [c*x-s*z,y,s*x+c*z].forEach((value,axis)=>{
    min[axis]=Math.min(min[axis],value);max[axis]=Math.max(max[axis],value);
   });
  }
  return {min,max};
 }
 function writeScenePose(id,pose){
  if(id!=='main')sceneItem(id).pose=pose;
  else if(Object.keys(sceneOrigin).every(key=>pose[key]===0))delete project.scenePose;
  else project.scenePose=pose;
 }
 function setScenePose(id,pose){
  delete connectionMap()[id];
  writeScenePose(id,pose);
  updateConnections();
 }
 function connectionCycle(id,anchor){
  const visited=new Set([id]);
  for(let current=anchor;current;current=connectionMap()[current]?.anchor){
   if(visited.has(current))return true;
   visited.add(current);
  }
  return false;
 }
 function updateConnections(){
  const rules=connectionMap(),connections=Object.keys(rules);
  if(!connections.length)return;
  const assemblies=new Map(sceneAssemblies().map(assembly=>[assembly.id,assembly]));
  const done=new Set();
  function position(id){
   if(done.has(id)||!rules[id])return;
   const {anchor,side,turn}=rules[id],reference=assemblies.get(anchor),child=assemblies.get(id);
   if(!reference||!child)return;
   position(anchor);
   const right=side==='right',referencePose=scenePose(anchor),yaw=referencePose.angle+turn;
   const angle=((yaw+180)%360+360)%360-180;
   const referenceBounds=reference.bounds,own=child.bounds;
   // Align the ends of the rails in their local coordinate systems, before applying world rotations.
   const farEdge=turn!==0&&((turn>0)===right);
   const endDepth=(assembly,far)=>assembly.interior!==far?assembly.bounds.d:0;
   const end=sceneTransform({...reference,pose:referencePose})([
    referenceBounds.x+(right?referenceBounds.w:0),referenceBounds.y,
    turn===0?referenceBounds.d/2:endDepth(reference,farEdge)
   ]);
   const start=sceneTransform({...child,pose:{...sceneOrigin,angle}})([
    own.x+(right?0:own.w),own.y,turn===0?own.d/2:endDepth(child,!farEdge)
   ]);
   const millimetres=axis=>clampScene(Math.round((end[axis]-start[axis])*1e6)/1000);
   writeScenePose(id,{x:millimetres(0),y:millimetres(1),z:millimetres(2),angle});
   done.add(id);
  }
  connections.forEach(position);
 }
 function joinSceneSystem(){
  const anchor=$('studioSceneReference').value;
  if(!anchor||connectionCycle(selectedSystem,anchor))throw Error('Bir sistem kendi birleşim grubuna bağlanamaz.');
  motionSettingsChanged();
  (project.sceneConnections??={})[selectedSystem]={anchor,side:$('studioJoinSide').value,turn:Number($('studioJoinTurn').value)};
  updateConnections();renderSceneEditor();renderPreviews();
  sceneMessage(sceneName(selectedSystem)+' · '+$('studioJoinTurn').selectedOptions[0].textContent+' birleşim oluşturuldu.');
 }
 function renderSceneDirections(){
  const target=$('studioSceneDirections');target.replaceChildren();
  const model=sceneItem(selectedSystem)||project;
  if(project.accessoryOnly&&selectedSystem==='main')return;
  const dimensions=model===project?dims():sceneDimensions(model);
  const recipe=ProfilXSystemCatalog.model(model);
  const choices=ProfilXMontage.options(model.system,model);
  if(choices.length<2&&!ProfilXMontage.hasHandle(model.system)){el('p','Bu sistem sabit.',target);return;}
  for(const pane of ProfilXMontage.panels(model,dimensions)){
   if(ProfilXMontage.linkedGiyotin(model.system)&&pane.id>1)continue;
   const input=el('select',null,el('label','Panel '+pane.id,target));
   for(const key of choices)el('option',ProfilXMontage.labels[key],input).value=key;
   input.value=pane.motion;
   input.disabled=Boolean(recipe?.cut&&!recipe.thermal);
   input.onchange=()=>perform(()=>{
    motionSettingsChanged();
    model.panelSetup={...model.panelSetup,[pane.id]:{...model.panelSetup?.[pane.id],motion:input.value}};
    resetMotion();renderPanelControls();renderSequence();renderSceneEditor();renderPreviews();
   });
   renderHandleChoice(target,model,pane,value=>{
    motionSettingsChanged();
    model.panelSetup={...model.panelSetup,[pane.id]:{...model.panelSetup?.[pane.id],handle:value}};
    renderPanelControls();renderPreviews();
   },'Panel '+pane.id+' · Açma kolu');
  }
 }
 const sceneInput={
  x:'studioSceneX',y:'studioSceneY',z:'studioSceneZ',angle:'studioSceneAngle',
  width:'studioSceneWidth',height:'studioSceneHeight',depth:'studioSceneDepth',panels:'studioScenePanels',
  name:'studioSceneName',system:'studioSceneType',series:'studioSceneSeries',color:'studioSceneColor',glassColor:'studioSceneGlass'
 };
 function sceneProfileChoices(){
  const model=sceneItem(selectedSystem)||project;
  if(selectedSystem==='main'&&project.accessoryOnly)return [];
  if(ProfilXMontage.linkedGiyotin(model.system)){
   return model.system==='tam'?[...ProfilXVertiflexTwin.profileSections,'seal','handle','hinge']:
    [...ProfilXVertiflexTwin.profileSections.filter(key=>!['37x127','motorSeal'].includes(key)),'seal','handle'];
  }
  const foldHardware=model.system==='folding'?['hinge','runner']:[];
  return ['frame',...(ProfilXMontage.glaze(model.system)?['seal']:[]),...foldHardware,
   ...(ProfilXMontage.hasHandle(model.system)?['handle']:[])];
 }
 function renderSceneProfiles(){
  const keys=sceneProfileChoices(),list=$('studioTamProfileList');
  const names=ProfilXMontage.linkedGiyotin((sceneItem(selectedSystem)||project).system)?ProfilXVertiflexTwin.names:sceneFinishNames;
  const listKey=keys.join(',');
  if(list.dataset.keys!==listKey){
   list.dataset.keys=listKey;
   list.replaceChildren();
   for(const key of keys){
    const button=el('button',null,list);button.type='button';button.value=key;
    const thumbnail=el('canvas',null,button);thumbnail.width=120;thumbnail.height=80;thumbnail.setAttribute('aria-hidden','true');
    if(key==='runner'){
     const ctx=thumbnail.getContext('2d');
     ctx.fillStyle='#8ba6b0';ctx.fillRect(28,25,64,22);
     ctx.fillStyle='#20363d';
     for(const x of [40,80]){ctx.beginPath();ctx.arc(x,49,9,0,Math.PI*2);ctx.fill();}
    }else ProfilXVertiflexTwin.drawSection(thumbnail,key);
    const label=el('span',names[key],button);
    if(/^\d+x\d+$/.test(key)){
     const size=key.replace('x','×');
     el('small',tambalkonProfileCodes[key]||size,label);button.title=size+' mm';
    }
    button.onclick=()=>chooseSceneDetail(detailKey===key?'':key);
   }
  }
  $('studioTamProfiles').hidden=!keys.length;
  $('studioDetail').hidden=!detailKey;
  $('studioDetailLabel').textContent=detailKey?(names[detailKey]||detailKey)+' · yakın plan':'';
  for(const button of list.children)button.setAttribute('aria-pressed',String(detailKey===button.value));
 }
 function chooseSceneDetail(key){
  detailKey=key;detailAngle=-.8;
  $('studioTwinProfile').value=selectedSystem==='main'?key:'';
  renderSceneProfiles();perform(renderPreviews);
 }
 function renderSceneEditor(){
  const systemsSelect=$('studioSceneSelected'),reference=$('studioSceneReference'),previousReference=reference.value;
  systemsSelect.replaceChildren();reference.replaceChildren();
  for(const id of ['main',...sceneSystems().map(item=>item.id)]){
   el('option',sceneName(id),systemsSelect).value=id;
   if(id!==selectedSystem)el('option',sceneName(id),reference).value=id;
  }
  if([...reference.options].some(option=>option.value===previousReference))reference.value=previousReference;
  systemsSelect.value=selectedSystem;
  const item=sceneItem(selectedSystem),pose=scenePose(selectedSystem);
  for(const [key,id] of Object.entries(sceneInput))$(id).value=(item?.[key]??pose[key])??'';
  syncSceneColor();
  $('studioSceneType').disabled=Boolean(item?.catalogueSelected);
  $('studioSceneSeries').readOnly=Boolean(item?.catalogueSelected);
  $('studioSceneStockGroup').hidden=!ProfilXSystemCatalog.model(item)?.cut;
  $('studioSceneStock').value=item?.catalogStock||'';
  $('studioAddSystem').disabled=$('studioCloneSystem').disabled=sceneSystems().length>=sceneMaxSystems;
  for(const id of ['studioSceneTypeGroup','studioSceneSeriesGroup','studioSceneNameGroup','studioSceneSizes','studioSceneRemove'])$(id).hidden=!item;
  $('studioSceneRelative').hidden=!reference.options.length;
  const connection=connectionMap()[selectedSystem];
  $('studioDetachSystem').hidden=!connection;
  if(connection){
   reference.value=connection.anchor;
   $('studioJoinSide').value=connection.side;
   $('studioJoinTurn').value=connection.turn;
  }
  $('studioSceneDepthGroup').hidden=!item||!roofs.has(item.system);
  const recipe=ProfilXSystemCatalog.model(item);
  $('studioScenePanelsGroup').hidden=!item||Boolean(recipe?.cut)||ProfilXMontage.linkedGiyotin(item.system);
  $('studioSceneGlassGroup').hidden=!item||Boolean(recipe?.cut)||!ProfilXMontage.glaze(item.system);
  $('studioSceneToggle').hidden=!item||!hasOpening(item);
  $('studioMoveSystem').setAttribute('aria-pressed',String(moveSystem));
  $('studioModel').classList.toggle('studio-place-active',moveSystem);
  renderSceneProfiles();
  try{renderSceneDirections();renderMechanism();}catch(error){$('studioSceneDirections').textContent=error.message;}
 }
 function selectSceneSystem(id){
  if(id!==selectedSystem){selectedSystem=id;detailKey='';$('studioTwinProfile').value='';}
  renderSceneEditor();perform(renderPreviews);
 }
 async function addConfiguredSystem(system,series,spec,entry){
  const owner=project;
  try{
   if(spec){addLayer(spec.kind,null,spec.id);renderLayerPlacement();renderPreviews();return;}
   if(!await authorizeDesign({system,series},owner)||project!==owner)return;
   addSceneSystem(false,{system,series,entry});
  }catch(error){sceneMessage(error.message);}
 }
 function addSceneSystem(copy=false,choice=null){
  motionSettingsChanged();
  if(sceneSystems().length>=sceneMaxSystems)return;
  const current=sceneAssemblies(),right=Math.max(...current.map(assembly=>sceneBox(assembly,true).max[0]));
  const source=sceneItem(selectedSystem)||project;
  const system=choice?.system||(project.accessoryOnly&&selectedSystem==='main'?'sliding':source.system);
  const linked=ProfilXMontage.linkedGiyotin(system);
  const item={id:newId(),system,catalogueSelected:Boolean(choice||source.catalogueSelected),series:choice?.series||(copy?source.series:''),name:(copy?(source.name||systems[system])+' · Kopya':systems[system]).slice(0,70),
   width:Math.max(linked?250:100,Math.min(50000,Math.round(Number(source.width)||2400))),
   height:Math.max(linked?500:100,Math.min(15000,Math.round(Number(source.height)||2200))),
   depth:Math.max(100,Math.min(30000,Math.round(Number(source.depth)||2500))),
   panels:linked?3:Math.max(1,Math.min(48,Math.round(Number(source.panels)||3))),color:source.color,
   glassColor:source.glassColor==='custom'?'clear':source.glassColor,
   ...ProfilXSystemCatalog.defaults(choice?.entry),
   ...(copy?{layoutRows:source.layoutRows||1,panelSetup:JSON.parse(JSON.stringify(source.panelSetup||{})),
    catalogId:source.catalogId,catalogStock:source.catalogStock,catalogStockByCode:{...source.catalogStockByCode},
    glassUnit:source.glassUnit,productionSource:source.productionSource}:{}),
   pose:{...sceneOrigin,x:clampScene((right+.16)*1000),y:scenePose(selectedSystem).y,z:scenePose(selectedSystem).z}};
  (project.sceneSystems??=[]).push(item);
  moveSystem=true;
  $('studioSceneEditor').open=true;
  modelZoom=1;
  selectSceneSystem(item.id);
  sceneMessage('Sistem eklendi. Ölçülerini düzenleyin veya çizimde tutup sürükleyin.');
 }
 async function addSceneDrawing(){
  const id=$('studioSceneDrawing').value;
  if(!id)throw Error('Sahneye eklenecek çizimi seçin.');
  const owner=project,record=await savedDrawing(id);
  if(project!==owner)return;
  const data=drawingData(record),linked=ProfilXMontage.linkedGiyotin(data.system);
  if(!await authorizeDesign(data,owner)||project!==owner)return;
  const color=/^#[0-9a-f]{6}$/i.test(data.color||'')?data.color:'#3e4b53';
  const glassColor=Object.hasOwn(glazing,data.glassColor)?data.glassColor:'clear';
  const right=Math.max(...sceneAssemblies().map(assembly=>sceneBox(assembly,true).max[0]));
  const x=clampScene((right+.16)*1000);
  const body={id:newId(),system:data.system,name:(data.drawingName||data.name||systems[data.system]).slice(0,70),
   width:Number(data.width),height:Number(data.height),depth:Number(data.depth)||2500,
   panels:linked?3:Number(data.panels)||1,layoutRows:data.frames?.[0]?.rows||1,panelSetup:data.panelSetup,
   color,glassColor,claddingColor:data.claddingColor,series:data.series||'',productionSource:data.productionSource,
   catalogId:data.catalogId,catalogStock:data.catalogStock,catalogStockByCode:data.catalogStockByCode,glassUnit:data.glassUnit,
   production:{parts:data.parts||[],glass:data.glass||[],warning:data.drawingWarning||''},
   pose:{...sceneOrigin,x}};
  const additional=importedFaces(data,color,glassColor).map(item=>({...item,productionParent:body.id,pose:{...item.pose,x:item.pose.x+x}}));
  const entries=[body,...additional];
  if(entries.length+sceneSystems().length>sceneMaxSystems)throw Error('Bu çizim için sahnede yeterli yer yok.');
  if(!entries.every(validSceneSystem))throw Error('Çizimin sahneye eklenebilmesi için ölçülerini kontrol edin.');
  motionSettingsChanged();
  (project.sceneSystems??=[]).push(...entries);
  let anchor=body.id;
  for(const [index,item] of additional.entries()){
   const turn=data.frames[index+1].turn;
   if([0,45,-45,90,-90].includes(turn)){
    (project.sceneConnections??={})[item.id]={anchor,side:'right',turn:-turn};
   }
   anchor=item.id;
  }
  updateConnections();
  moveSystem=false;modelZoom=1;selectSceneSystem(body.id);
  sceneMessage(body.name+' sahneye eklendi.');
 }
 async function changeSceneField(key){
  const item=sceneItem(selectedSystem),current=scenePose(selectedSystem);
  const input=$(sceneInput[key]),value=input.value.trim();
  if(key==='system'&&item&&isDealerDesign({system:value})&&!dealerVerified){
   const owner=project;
   input.value=item.system;
   if(!await authorizeDesign({system:value},owner)||project!==owner||item!==sceneItem(selectedSystem))return;
  }
  motionSettingsChanged();
  if(key in sceneOrigin){
   const pose={...current,[key]:number(value,input.parentElement.firstChild.textContent,key==='angle'?-360:-sceneLimit,key==='angle'?360:sceneLimit)};
   setScenePose(selectedSystem,pose);
  }else if(item){
   const next={...item,[key]:input.type==='number'?Number(value):value};
   if(key==='system'&&value!==item.system)next.series='';
   if(key==='system'){
    if(item.name===systems[item.system])next.name=systems[value];
    next.layoutRows=1;
    if(ProfilXMontage.linkedGiyotin(value)){
     next.width=Math.max(250,next.width);next.height=Math.max(500,next.height);next.panels=3;
    }
   }
   if(!validSceneSystem(next))throw Error('Sistem adı ve ölçülerini kontrol edin. Tambalkon ve Vertiflex en az 250 × 500 mm olmalıdır.');
   if(['system','series','width','height','depth','panels'].includes(key)&&next[key]!==item[key]){
    delete item.production;
   }
   Object.assign(item,next);
   if(key==='system'){
    detailKey='';
    delete item.panelSetup;
    if(motion.systems)delete motion.systems[item.id];
   }
  }
  updateConnections();renderSceneEditor();renderPreviews();sceneMessage('');
 }
 function positionSceneRelative(direction){
  motionSettingsChanged();
  const reference=$('studioSceneReference').value,assemblies=sceneAssemblies();
  const anchor=assemblies.find(assembly=>assembly.id===reference),selected=assemblies.find(assembly=>assembly.id===selectedSystem);
  if(!anchor||!selected)return;
  const sideways=direction==='left'||direction==='right';
  const axis=sideways?0:2;
  const angle=sideways?anchor.pose.angle*Math.PI/180:0;
  const other=sceneBox(anchor,true,angle),own=sceneBox(selected,true,angle);
  const positive=direction==='back'||direction==='right';
  const centered=index=>(other.min[index]+other.max[index]-own.min[index]-own.max[index])/2;
  const edge=positive?other.max[axis]-own.min[axis]+.10:other.min[axis]-own.max[axis]-.10;
  const u=sideways?edge:centered(0),v=sideways?centered(2):edge;
  const c=Math.cos(angle),s=Math.sin(angle),current=scenePose(selectedSystem);
  const offset=(value,delta,label)=>number(Math.round(value+delta*1000),label,-sceneLimit,sceneLimit);
  const x=offset(current.x,c*u+s*v,'Yatay konum');
  const y=offset(current.y,other.min[1]-own.min[1],'Düşey konum');
  const z=offset(current.z,-s*u+c*v,'Derinlik konumu');
  setScenePose(selectedSystem,{...current,x,y,z});
  renderSceneEditor();renderPreviews();
  const labels={front:'önüne',back:'arkasına',left:'soluna',right:'sağına'};
  sceneMessage(sceneName(selectedSystem)+' referans sistemin '+labels[direction]+' alındı.');
 }
 function toggleSceneSystem(){
  checkClip();
  const item=sceneItem(selectedSystem);
  if(!item||!hasOpening(item))return;
  const states=motion.systems??={},start=states[item.id]||0,end=start>.5?0:1;
  const linked=ProfilXMontage.linkedGiyotin(item.system);
  const duration=sceneMotionDuration(item,Math.abs(end-start));
  animate(Math.max(1,duration),t=>{
   const amount=linked?ProfilXVertiflexTwin.motorProgress(t*duration,duration):item.system==='folding'?t:ease(t);
   states[item.id]=start+(end-start)*amount;
  });
 }
 function initSceneEditor(){
  const act=(id,fn)=>{$(id).onclick=()=>{
   try{fn();}catch(error){sceneMessage(error.message);}
  };};
  act('studioAddSystem',()=>$('drawingSceneSetup').showModal());
  act('studioCloneSystem',()=>addSceneSystem(true));
  $('studioAddSceneDrawing').onclick=()=>addSceneDrawing().catch(error=>sceneMessage(error.message));
  act('studioJoinSystem',joinSceneSystem);
  act('studioDetachSystem',()=>{
   motionSettingsChanged();
   delete connectionMap()[selectedSystem];
   renderSceneEditor();sceneMessage('Birleşme ayrıldı. Sistem mevcut konumunda kaldı.');
  });
  act('studioMoveSystem',()=>{
   moveSystem=!moveSystem;
   $('studioSceneEditor').open=moveSystem||$('studioSceneEditor').open;
   renderSceneEditor();renderPreviews();
   sceneMessage(moveSystem?'Sistemi tutup sürükleyin. Derinlik için Z alanını veya referans sistem düğmelerini kullanın.':'');
  });
  act('studioFitScene',()=>{modelZoom=1;renderPreviews();});
  $('studioSaveScene').onclick=async()=>{
   const button=$('studioSaveScene');button.disabled=true;
   try{await save(true);sceneMessage('Sahne proje kaydına eklendi.');}
   catch(error){sceneMessage(error.message);status(error.message);}
   finally{button.disabled=false;}
  };
  act('studioSceneBefore',()=>positionSceneRelative('front'));
  act('studioSceneAfter',()=>positionSceneRelative('back'));
  act('studioSceneLeft',()=>positionSceneRelative('left'));
  act('studioSceneRight',()=>positionSceneRelative('right'));
  act('studioSceneToggle',toggleSceneSystem);
  act('studioSceneRemove',()=>{
   const id=selectedSystem;
   if(!sceneItem(id))return;
   motionSettingsChanged();
   resetMotion();
   for(const [child,rule] of Object.entries(connectionMap())){
    if(child===id||rule.anchor===id)delete connectionMap()[child];
   }
   project.sceneSystems=sceneSystems().filter(item=>item.id!==id);
   if(!project.sceneSystems.length)delete project.sceneSystems;
   selectSceneSystem('main');sceneMessage('Sistem sahneden kaldırıldı.');
  });
  $('studioSceneSelected').onchange=()=>selectSceneSystem($('studioSceneSelected').value);
  for(const [key,id] of Object.entries(sceneInput))$(id).onchange=()=>{
   changeSceneField(key).catch(error=>{renderSceneEditor();sceneMessage(error.message);});
  };
  act('studioDetailRotate',()=>{detailAngle+=Math.PI/4;renderPreviews();});
  act('studioDetailClose',()=>chooseSceneDetail(''));
 }
 const placementFields={
  name:'studioPlacementName',shape:'studioPlacementShape',axis:'studioPlacementAxis',
  length:'studioPlacementLength',width:'studioPlacementWidth',height:'studioPlacementHeight',
  x:'studioPlacementX',y:'studioPlacementY',z:'studioPlacementZ',color:'studioPlacementColor'
 };
 function cutsForPlacement(){
  const profiles=project.accessoryOnly?[]:project.parts.filter(part=>part&&part.code&&Number(part.length)>0);
  return profiles.concat(project.layers.flatMap(layer=>{
   try{return ProfilXFabrication.calculate(layer).partList;}
   catch(_){return ProfilXFabrication.verifiedCuts(layer);}
  }));
 }
 const placed=()=>project.profilePlacements.find(item=>item.id===selectedProfile);
 const within=(value,min,max)=>typeof value==='number'&&Number.isFinite(value)&&value>=min&&value<=max;
 function validPlacement(item){
  return item&&typeof item.id==='string'&&/^[0-9a-f-]{36}$/.test(item.id)&&typeof item.name==='string'&&item.name.length<=70
   &&['vertical','horizontal','depth'].includes(item.axis)&&['tube','angle','channel','solid'].includes(item.shape)
   &&/^#[0-9a-f]{6}$/i.test(item.color)&&within(item.length,10,50000)&&within(item.width,5,500)&&within(item.height,5,500)
   &&within(item.x,-50000,100000)&&within(item.y,-50000,100000)&&within(item.z,-50000,100000);
 }
 function renderPlacement(){
  const source=$('studioProfileSource'),selection=$('studioProfileSelected');
  source.replaceChildren();selection.replaceChildren();
  el('option','Özel profil',source).value='';
  cutsForPlacement().forEach((part,index)=>{el('option',part.code+' · '+(part.name||'Profil')+' · '+fmt(Number(part.length))+' mm',source).value=String(index);});
  source.value=profileSource;
  el('option','Profil seçin',selection).value='';
  for(const item of project.profilePlacements)el('option',item.name,selection).value=item.id;
  selection.value=selectedProfile;
  const item=placed();
  $('studioProfileFields').hidden=$('studioRemoveProfile').disabled=!item;
  if(item)for(const [key,id] of Object.entries(placementFields))$(id).value=item[key];
  $('studioProfileStatus').textContent=item?'Profili model üzerinde sürükleyin. Derinliği ve boyutları aşağıdan değiştirin.':'Kesim listesinden profil seçin veya özel bir profil yerleştirin.';
 }
 function placeProfile(){
  motionSettingsChanged();
  if(project.profilePlacements.length>=24)throw Error('Projeye en fazla 24 profil yerleştirilebilir.');
  const bounds=projectBounds();
  const part=profileSource===''?null:cutsForPlacement()[Number(profileSource)];
  const shape=({corner:'angle',track:'channel',guide:'channel',cover:'solid'})[part?.shape]||'tube';
  const item={id:newId(),name:(part?(part.code+' · '+(part.name||'Profil')):'Profil '+(project.profilePlacements.length+1)).slice(0,70),
   axis:'vertical',shape,length:Math.min(50000,Math.max(10,Number(part?.length)||Math.round(bounds.h*650))),
   width:45,height:45,x:Math.round((bounds.x+bounds.w*.45)*1000),y:Math.round(bounds.y*1000),z:-60,
   color:/^#[0-9a-f]{6}$/i.test(part?.color)?part.color:project.color};
  if(!validPlacement(item))throw Error('Profil konumunu ve ölçülerini kontrol edin.');
  project.profilePlacements.push(item);selectedProfile=item.id;
  renderPlacement();renderPreviews();
 }
 function setPlacement(field,value){
  const item=placed();if(!item)return;
  motionSettingsChanged();
  const next={...item,[field]:['length','width','height','x','y','z'].includes(field)?(value.trim()?Number(value):NaN):value};
  if(!validPlacement(next))throw Error('Geçerli bir profil ölçüsü, konumu veya renk girin.');
  Object.assign(item,next);
  renderPlacement();renderPreviews();
 }
 const foldingTime=count=>count*1450;
 function animationSpeed(system){
  if(system==='folding'||system==='screenPleated')return 3000;
  if(system==='sliding'||system==='screenSlide')return 3400;
  if(roofs.has(system)||system==='guillotine')return 3900;
  return 2500;
 }
 function sceneMotionDuration(item,fraction=1){
  if(item.system==='folding')return Math.max(1,foldingTime(ProfilXMontage.foldingSteps(ProfilXMontage.panels(item,sceneDimensions(item))).size)*fraction);
  if(!ProfilXMontage.linkedGiyotin(item.system))return animationSpeed(item.system);
  return ProfilXVertiflexTwin.motorDuration(fraction*ProfilXVertiflexTwin.travel(item.height/1000,0),item.system==='tam');
 }
 function videoMotion(allowStill=false){
  const scope=project.motionScope;
  const panelsForVideo=scope==='layers'?[]:panels();
  const layersForVideo=scope==='base'?[]:visibleLayers();
  const baseActive=panelsForVideo.some(item=>item.motion!=='fixed'||item.blind);
  const systemsForVideo=scope==='base'?[]:sceneSystems().filter(hasOpening);
  const layersActive=layersForVideo.some(item=>item.direction!=='fixed')||systemsForVideo.length>0;
  if(!baseActive&&!layersActive&&!allowStill)throw Error('Seçilen video kapsamında hareketli sistem bulunmuyor.');
  const sequence=project.motionOrder==='custom'?orderedMotion():[];
  const order=sequence.length>1?'custom':baseActive&&layersActive&&project.motionOrder!=='custom'?project.motionOrder:'together';
  const foldSteps=project.system==='folding'?ProfilXMontage.foldingSteps(panelsForVideo):new Map();
  const foldDuration=Math.max(foldingTime(foldSteps.size),...systemsForVideo.filter(item=>item.system==='folding').map(item=>sceneMotionDuration(item)));
  const plan={foldSteps,foldDuration,panelIds:new Set(panelsForVideo.map(item=>item.id)),layerIds:new Set(layersForVideo.map(item=>item.id)),
   systemsForVideo,sceneDuration:Math.max(0,...systemsForVideo.filter(item=>ProfilXMontage.linkedGiyotin(item.system)).map(item=>sceneMotionDuration(item))),
   sequence:new Map(sequence.map((item,index)=>[item.key,index])),order,hasMotion:baseActive||layersActive};
  if(isLinked()&&baseActive)plan.twinTiming=twinCycleTiming(panelsForVideo,layersForVideo,plan);
  return plan;
 }
 function twinCycleTiming(panelsForVideo,layersForVideo,plan){
  const driver=panelsForVideo.find(panel=>panel.id===1&&panel.motion!=='fixed');
  const panels=driver?[{key:'panel:1',duration:twinPanelDuration(1),start:0,motor:true}]:[];
  const layers=layersForVideo.filter(layer=>layer.direction!=='fixed').map(layer=>({key:'layer:'+layer.id,duration:2600,start:0,motor:false}));
  for(const item of plan.systemsForVideo)layers.push({key:'system:'+item.id,duration:sceneMotionDuration(item),start:0,
   motor:ProfilXMontage.linkedGiyotin(item.system)});
  const longest=panels[0]?.duration??0,layerTime=Math.max(0,...layers.map(item=>item.duration));
  let open=Math.max(longest,layerTime);
  if(plan.order==='custom'){
   open=0;
   const sorted=[...panels,...layers].sort((a,b)=>plan.sequence.get(a.key)-plan.sequence.get(b.key));
   for(const item of sorted){item.start=open;open+=item.duration;}
  }else{
   for(const item of panels)item.start=longest-item.duration+(plan.order==='layersFirst'?layerTime:0);
   if(plan.order==='baseFirst')for(const item of layers)item.start=longest;
   if(plan.order!=='together')open=longest+layerTime;
  }
  const clean=Boolean(driver&&isTambalkon()&&$('studioRecordCleaning').checked);
  const {cleaningDuration,cleaningHold}=ProfilXVertiflexTwin;
  return {open,hold:clean?2*cleaningDuration+cleaningHold:1400,clean,height:dims().h,items:new Map([...panels,...layers].map(item=>[item.key,item]))};
 }
 function cycleState(t,plan,frame=motion){
  const loop=(value,curve=ease)=>{
   const v=Math.max(0,Math.min(1,value));
   return v<.37?curve(v/.37):v<.57?1:1-curve((v-.57)/.43);
  };
  const linear=value=>value;
  const base=loop(plan.order==='baseFirst'?t*2:plan.order==='layersFirst'?t*2-1:t);
  const layers=loop(plan.order==='layersFirst'?t*2:plan.order==='baseFirst'?t*2-1:t);
  const fractionFor=(key,fallback)=>{
   if(plan.twinTiming){
    const {open,hold,items}=plan.twinTiming,item=items.get(key);
    if(!item)return 0;
    const elapsed=t*(2*open+hold);
    const time=Math.min(elapsed,2*open+hold-elapsed)-item.start;
    return item.motor?ProfilXVertiflexTwin.motorProgress(time,item.duration):ease(Math.max(0,Math.min(1,time/item.duration)));
   }
   if(plan.order!=='custom')return fallback;
   const index=plan.sequence.get(key);
   return index===undefined?0:ProfilXMontage.sequenceProgress(t,index,plan.sequence.size);
  };
  for(const layer of visibleLayers())frame.layers[layer.id]=layer.direction==='fixed'||!plan.layerIds.has(layer.id)?0:fractionFor('layer:'+layer.id,layers);
  const foldLayer=loop(plan.order==='layersFirst'?t*2:plan.order==='baseFirst'?t*2-1:t,linear);
  frame.systems=Object.fromEntries(plan.systemsForVideo.map(item=>[item.id,fractionFor('system:'+item.id,item.system==='folding'?foldLayer:layers)]));
  if(plan.twinTiming){
   const {open,hold,clean,height}=plan.twinTiming;
   setTwinOpening(frame,fractionFor('panel:1',0),height);
   const inside=t*(2*open+hold)-open;
   const tilt=ProfilXVertiflexTwin.cleaningDuration;
   frame.cleaning=clean?Math.max(0,Math.min(1,inside/tilt,(hold-inside)/tilt)):0;
   return;
  }
  frame.cleaning=0;
  const foldBase=loop(plan.order==='baseFirst'?t*2:plan.order==='layersFirst'?t*2-1:t,linear);
  for(const panel of panels()){
   const fraction=plan.foldSteps.has(panel.id)?fractionFor('panel:folding',foldBase)
    :plan.panelIds.has(panel.id)?fractionFor('panel:'+panel.id,base):0;
   frame.open[panel.id]=panel.motion==='fixed'?0:fraction;
   if(panel.blind){frame.blind[panel.id]=1-.84*fraction;frame.tilt[panel.id]=fraction;}
  }
 }
 function playCycle(){
  checkClip();
  const plan=videoMotion();
  animate(sequenceDuration(plan,8500,11600,true),t=>cycleState(t,plan));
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
   $('studioLiveStage').hidden=false;
   const video=$('studioLiveVideo');
   video.muted=true;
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
  flushDraft();
  dragging=null;
  readyClip();
  cancelPlayback();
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
 async function recordClip(){
  checkClip();
  const plan=videoMotion(),selection=$('studioClipMode').value;
  if(selection==='photo'&&(!image||project.corners.length!==4))throw Error('Montaj fotoğrafını seçip dört köşeyi işaretleyin.');
  if(selection==='camera'&&!liveStream){
   try{await startLiveCamera();}catch(error){throw Error(error.message);}
  }
  if(selection==='camera'&&(!liveStream||!$('studioLiveVideo').videoWidth))throw Error('Kamera görüntüsü hazır olduğunda videoyu yeniden başlatın.');
  if(studioStep!==2)return;
  checkClip();
  if(typeof MediaRecorder==='undefined'||!HTMLCanvasElement.prototype.captureStream)
   throw Error('Bu cihazda video üretimi desteklenmiyor. Aç / kapa animasyonunu ekranda oynatabilirsiniz.');
  const mimeType=['video/webm;codecs=vp8','video/webm','video/mp4','video/webm;codecs=vp9'].find(type=>MediaRecorder.isTypeSupported(type));
  if(!mimeType)throw Error('Cihaz uygun video biçimini desteklemiyor. Animasyonu ekrandan oynatabilirsiniz.');
  const canvas=document.createElement('canvas');
  const sharp=isTambalkon()&&selection==='model';
  canvas.width=sharp?1240:760;canvas.height=sharp?820:460;
  const context=canvas.getContext('2d');
  function draw(){
   if(selection==='photo'){drawPhotoInto(canvas,motion,false);return;}
   if(selection==='camera'){
    const video=$('studioLiveVideo'),r=video.videoWidth?Math.max(canvas.width/video.videoWidth,canvas.height/video.videoHeight):0;
    context.fillStyle='#0d2531';context.fillRect(0,0,canvas.width,canvas.height);
    if(video.videoWidth&&video.videoHeight)
     context.drawImage(video,(canvas.width-video.videoWidth*r)/2,(canvas.height-video.videoHeight*r)/2,video.videoWidth*r,video.videoHeight*r);
    renderModel(overlayBuffer,motion,{transparent:true,scale:Number($('studioLiveScale').value),offset:cameraOffset});
    context.drawImage(overlayBuffer,0,0,canvas.width,canvas.height);
    return;
   }
   renderModel(canvas);
  }
  cycleState(0,plan);draw();
  const stream=canvas.captureStream(24);
  const duration=sequenceDuration(plan,8500,11600);
  const videoBitsPerSecond=plan.twinTiming?Math.min(2400000,Math.floor(96000000000/duration)):2400000;
  let recorder;
  try{recorder=new MediaRecorder(stream,{mimeType,videoBitsPerSecond});}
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
   const link=$('studioClipDownload');link.href=clipUrl;link.download='OptiProfil-montaj.'+(mimeType.includes('mp4')?'mp4':'webm');
   link.hidden=Boolean(window.ProfilX);
   $('studioClipStatus').textContent='Video hazır. Aşağıdaki oynatıcıdan izleyin.';
  }
  recorder.onerror=()=>{recorder.onstop=null;finish(true);};
  recorder.onstop=()=>finish(false);
  try{recorder.start();}catch(error){finish(true);return;}
  button.disabled=true;
  animate(duration,t=>{cycleState(t,plan);draw();},readyClip,true);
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
 const accessoryLabel=layer=>layer.kind==='zip'?'ZIP perde':'Sineklik';
 const accessoryName=layer=>layer.name?.trim()||accessoryLabel(layer);
 const selectedLayer=()=>project.layers.find(layer=>layer.id===$('studioLayerSelect').value)||project.layers[0];
 const optionPairs=values=>values.map(value=>[value,value]);
 function control(parent,label,value,change,choices=null,type='text'){
  const labelNode=el('label',label,parent), input=el(choices?'select':'input',null,labelNode);
  if(choices)for(const [key,name] of choices)el('option',name,input).value=key;
  else{
   input.type=type;
   if(type==='number')input.step='any';
   if(type==='text')input.maxLength=120;
  }
  input.value=value??'';
  input[choices?'onchange':'oninput']=()=>change(input.value);
  if(type==='color')attachColorCode(input,'Özel '+label.toLocaleLowerCase('tr'));
  return input;
 }
 function sectionThumb(parent,code,shape){
  const catalogue=window.ProfilXSections?.[code]||window.ProfilXExtraSections?.[code];
  const diagram=ProfilXFabrication.shapes[shape];
  if(typeof catalogue!=='string'&&!diagram){el('span','—',parent);return;}
  const thumb=el('img',null,parent);thumb.className='studio-profile-thumb';thumb.alt=code+' kesiti';
  thumb.src=typeof catalogue==='string'&&catalogue.startsWith('data:image/')?catalogue:diagram?
   'data:image/svg+xml;charset=utf-8,'+encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48"><path d="'+diagram+'" fill="none" stroke="#24485a" stroke-width="1.75" stroke-linejoin="round"/></svg>'):'';
  if(!thumb.getAttribute('src')){thumb.remove();el('span','—',parent);}
 }
 function addLayer(kind,copy=null,catalog){
  if(project.layers.length>=12)throw Error('Bir projede en fazla 12 sineklik ve ZIP perde çizimi olabilir.');
  const spec=ProfilXFabrication.get(copy?.catalog||catalog)||ProfilXFabrication.manuals.find(item=>item.kind===kind);
  const layer=copy?JSON.parse(JSON.stringify(copy)):{
   name:accessoryLabel({kind})+' '+(project.layers.filter(item=>item.kind===kind).length+1),kind,catalog:spec.id,
   width:Math.min(900,project.width),height:Math.min(spec.id==='windhager'?1100:kind==='screen'?2000:2400,project.height),
   profileColor:project.color,fabricColor:kind==='zip'?'#716658':'#42494e',fabric:kind==='zip'?'Screen %5':'Plise polyester',
   direction:spec.modes[0],stock:6000,qty:1,x:0,y:0,kit:'1300',side:'0',top:'0',parts:{},fabricW:'',fabricH:''
  };
  if(layer.kind==='zip'&&!project.accessoryOnly)layer.z=Math.max(0,Number(layer.z)||0);
  layer.id=newId();project.layers.push(layer);
  renderLayerList(layer.id);refresh();
 }
 function renderLayerList(id=$('studioLayerSelect').value){
  const select=$('studioLayerSelect');select.replaceChildren();
  if(!project.layers.length)el('option','Çizim ekleyin',select).value='';
  for(const layer of project.layers)el('option',accessoryName(layer),select).value=layer.id;
  if(project.layers.some(item=>item.id===id))select.value=id;
  $('studioAccessoryOnly').checked=project.accessoryOnly;
  renderLayerEditor();
 }
 function appendLayerCut(parent,layer,strict=false){
  const spec=ProfilXFabrication.get(layer.catalog);
  if(!spec)return [];
  const group=el('section',null,parent);
  el('h3',accessoryName(layer)+' · '+spec.brand+' '+spec.model,group);
  el('p',fmt(Number(layer.width))+' × '+fmt(Number(layer.height))+' mm · '+layer.qty+' adet · Profil '+layer.profileColor.toUpperCase()+
   ' · '+layer.fabric+' '+layer.fabricColor.toUpperCase(),group);
  if(spec.source){
   const link=el('a','Teknik katalog ve ölçü referansı',group);link.href=spec.source;link.target='_blank';link.rel='noopener';
   if(window.ProfilX?.serviceManual)link.onclick=event=>{event.preventDefault();window.ProfilX.serviceManual(spec.source);};
  }
  let data;
  try{data=ProfilXFabrication.calculate(layer);}
  catch(error){
   if(strict)throw Error(accessoryName(layer)+' · '+error.message);
   el('p',error.message,group);
   if(!ProfilXFabrication.complete(spec)){
    const verified=ProfilXFabrication.verifiedCuts(layer);
    if(verified.length){el('h4','Katalogda doğrulanan kesimler',group);profileTable(group,verified);}
   }
   return [];
  }
  profileTable(group,data.partList);
  const {w,h,qty}=data.fabric;
  const text=h==null?'Hazır tül kaseti · '+qty+' adet':(w==null?'Hazır pile paketi · kesilecek boy '+fmt(h)+' mm':fmt(w)+' × '+fmt(h)+' mm')+' · '+qty+' adet';
  el('p',(layer.kind==='zip'?'Kumaş · ':'Tül · ')+text,group);el('p',data.note,group);
  return data.partList;
 }
 function renderLayerEditor(){
  const target=$('studioLayerEditor');target.replaceChildren();
  const layer=selectedLayer();if(!layer)return;
  const group=el('fieldset',null,target);group.className='studio-accessory';el('legend',accessoryName(layer),group);
  const selected=ProfilXFabrication.get(layer.catalog);
  const options=ProfilXFabrication.manuals.filter(item=>item.kind===layer.kind&&
   (!ProfilXFabrication.hasAutomaticCuts(selected)||ProfilXFabrication.hasAutomaticCuts(item)));
  const spec=ProfilXFabrication.get(layer.catalog);
  const grid=el('div',null,group);grid.className='grid';
  const summary=el('div',null,group);
  const update=()=>{summary.replaceChildren();appendLayerCut(summary,layer);refresh();};
  control(grid,'Çizim adı',layer.name,value=>{
   layer.name=value;$('studioLayerSelect').selectedOptions[0].textContent=accessoryName(layer);
   update();
  });
  function changeCatalogue(value){
   layer.catalog=value;layer.parts={};layer.fabricW='';layer.fabricH='';
   layer.direction=ProfilXFabrication.get(value).modes[0];
   renderLayerEditor();refresh();
  }
  control(grid,'Marka',spec.brand,brand=>changeCatalogue(options.find(item=>item.brand===brand).id),
   optionPairs([...new Set(options.map(item=>item.brand))]));
  control(grid,'Seri / montaj',layer.catalog,changeCatalogue,
   options.filter(item=>item.brand===spec.brand).map(item=>[item.id,item.model+(ProfilXFabrication.complete(item)?'':' · Eksik kesim tablosu')]));
  el('p',ProfilXFabrication.complete(spec)?spec.reference:'Üretici föyünde tam kesim tablosu doğrulanana kadar bu seri önizleme için kullanılabilir.',group);
  control(grid,spec.id==='windhager'?'Net açıklık eni (mm)':'Dış en (mm)',layer.width,value=>{layer.width=value;update();},null,'number');
  control(grid,spec.id==='windhager'?'Net açıklık boyu (mm)':'Dış boy (mm)',layer.height,value=>{layer.height=value;update();},null,'number');
  for(const [key,label] of [['qty','Adet'],['stock','Profil stok boyu (mm)']])
   control(grid,label,layer[key],value=>{layer[key]=value;update();},null,'number');
  control(grid,'Profil rengi',layer.profileColor,value=>{layer.profileColor=value;update();},null,'color');
  control(grid,layer.kind==='zip'?'Perde kumaşı':'Sineklik tülü',layer.fabric,value=>{layer.fabric=value;update();},
   optionPairs(layer.kind==='zip'?ProfilXFabrication.zipFabrics:ProfilXFabrication.screenFabrics));
  control(grid,layer.kind==='zip'?'Perde rengi':'Tül rengi',layer.fabricColor,value=>{layer.fabricColor=value;update();},null,'color');
  if(spec.id==='fenestra'){
   control(grid,'Kit eni (mm)',layer.kit,value=>{layer.kit=value;update();},optionPairs(['1000','1300','1600','1900','2200']));
   for(const [key,label] of [['side','Yan braket sayısı'],['top','Üst/alt braket sayısı']])
    control(grid,label,layer[key],value=>{layer[key]=value;update();},optionPairs(['0','1','2']));
  }else if(spec.id!=='windhager'&&layer.kind!=='zip'){
   if(spec.fabricWidth==null)control(grid,'Tül/kumaş toplam en payı (mm)',layer.fabricW,value=>{layer.fabricW=value;update();},null,'number');
   if(spec.fabricHeight==null)control(grid,'Tül/kumaş toplam boy payı (mm)',layer.fabricH,value=>{layer.fabricH=value;update();},null,'number');
  }
  const partGrid=el('div',null,group);partGrid.className='grid';
  spec.parts.forEach((part,i)=>{
   const config=layer.parts[i]||{};
   const row=el('fieldset',null,partGrid);el('legend',part.name,row);
   sectionThumb(row,config.code||part.code,part.shape);
   const label=el('label','Kesim listesine ekle',row), checkbox=el('input',null,label);
   checkbox.type='checkbox';checkbox.checked=config.use!==false;
   const change=(key,value)=>{layer.parts[i]={...layer.parts[i],[key]:value};update();};
   checkbox.onchange=()=>change('use',checkbox.checked);
   if(!part.code&&layer.kind!=='zip')control(row,'Profil kodu',config.code,value=>change('code',value));
   if(part.allowance==null){
    if(layer.kind!=='zip')control(row,'Toplam kesim payı (mm)',config.allowance,value=>change('allowance',value),null,'number');
    else el('small','Katalog kesim değeri bekleniyor',row);
   }else el('small','Katalog · '+(part.axis==='w'?'En':'Boy')+' − '+fmt(part.allowance)+' mm',row);
  });
  const actions=el('div',null,group);actions.className='actions';
  const duplicate=el('button','Çizimi çoğalt',actions);duplicate.type='button';duplicate.onclick=()=>perform(()=>addLayer(layer.kind,layer));
  const remove=el('button','Çizimi kaldır',actions);remove.type='button';remove.onclick=()=>{
   if(!window.confirm(accessoryName(layer)+' projeden kaldırılsın mı?'))return;
   project.layers=project.layers.filter(item=>item!==layer);
   delete project.quote.prices[layer.id];
   if(!project.layers.length)project.accessoryOnly=false;
   renderLayerList();refresh();
  };
  group.insertBefore(grid,summary);group.insertBefore(partGrid,summary);group.insertBefore(actions,summary);
  appendLayerCut(summary,layer);
 }
 function renderLayerPlacement(){
  const target=$('studioLayerPlacement');target.replaceChildren();
  if(!project.layers.length)return;
  el('h2','Sineklik ve ZIP perde yerleşimi',target);
  for(const layer of project.layers){
   const g=el('fieldset',null,target);g.className='studio-accessory';el('legend',accessoryName(layer),g);
   const grid=el('div',null,g);grid.className='grid';
   if(layer.kind==='zip'&&!project.accessoryOnly)el('p','ZIP perde ana sistemin arkasında gösterilir.',g);
   for(const [key,label] of [['x','Sol kenardan (mm)'],['y','Alt kenardan (mm)'],['z',layer.kind==='zip'&&!project.accessoryOnly?'Arka kenardan ek mesafe (mm)':'Önden arkaya (mm)']])
    control(grid,label,layer[key]??0,v=>{layer[key]=v;refresh();},null,'number');
   const spec=ProfilXFabrication.get(layer.catalog);
   control(grid,'Toplanma yönü',layer.direction,v=>{layer.direction=v;refresh();},
    spec.modes.map(mode=>[mode,ProfilXFabrication.motionLabels[mode]]));
   control(grid,'3B görünüm',layer.visible===false?'hide':'show',v=>{layer.visible=v!=='hide';refresh();},
    [['show','Göster'],['hide','Gizle']]);
  }
 }
 function renderLayerMotion(){
  const parent=$('studioLayerMotion');parent.replaceChildren();
  for(const layer of project.layers.filter(item=>item.direction!=='fixed'&&item.visible!==false)){
   const button=el('button',accessoryName(layer)+((motion.layers[layer.id]||0)>.5?' · Kapat':' · Aç'),parent);
   button.type='button';button.onclick=()=>perform(()=>toggleLayer(layer.id));
  }
 }
 function toggleLayer(id){
  checkClip();
  const layer=project.layers.find(item=>item.id===id);
  if(!layer||layer.direction==='fixed')return;
  const start=motion.layers[id]||0,target=start>.5?0:1;
  animate(2600,t=>{motion.layers[id]=start+(target-start)*ease(t);});
 }
 function profileTable(parent,list){
  const t=el('table',null,parent),header=el('tr',null,el('thead',null,t)),body=el('tbody',null,t);
  ['Kesit','Profil kodu','Profil','Renk','Kesim (mm)','Adet','Stok (mm)'].forEach(label=>el('th',label,header));
  for(const item of list){
   const row=el('tr',null,body);sectionThumb(el('td',null,row),item.code,item.shape);
   for(const value of [item.code,item.name,item.color||'—',item.length,item.qty,item.stock])el('td',typeof value==='number'?fmt(value):value,row);
  }
 }
 function glassDetails(row){
  const panelId=String(row.name||'').match(/(?:cam|panel|p)\s*([0-9]+)\s*$/i);
  const panel=panelId&&(!/^Kasa\s+(?!1\b)/i.test(row.name))?panels().find(item=>item.id===Number(panelId[1])):null;
  const unit=row.unit||project.glassUnit;
  return {color:(glazing[row.color]||glassFinish()).name,unit:unit==='insulated'?'Isıcam':'Tek cam',
   combo:String(row.combo||'').trim()||'Belirtilmedi',
   blind:unit!=='insulated'?'Yok':row.blind==='yes'?'Var':row.blind==='no'?'Yok':panel?.blind?'Var':'Yok'};
 }
 function renderCutTargets(){
  const select=$('studioCutTarget'),selected=select.value;
  select.replaceChildren(new Option('Ana sistem','main'));
  for(const item of sceneSystems().filter(item=>!item.drawingFace&&!sceneItem(item.productionParent)))
   select.add(new Option(item.name+' · '+(item.series||systems[item.system]),item.id));
  if([...select.options].some(option=>option.value===selected))select.value=selected;
  $('studioCutTargetGroup').hidden=select.options.length<2;
 }
 function addThermalFormulaCut(){
  const status=$('studioThermalFormulaStatus');
  try{
   const code=$('studioThermalCode').value.trim(),name=$('studioThermalPart').value.trim();
   if(!code||!name)throw Error('Föydeki profil kodunu ve parça adını girin.');
   const basis=$('studioThermalAxis').value==='width'?Number(project.width):Number(project.height);
   const offset=number($('studioThermalOffset').value,'Kesim farkı',-10000,10000);
   const qty=number($('studioThermalQty').value,'Adet',1,1000,true);
   const stock=number($('studioThermalStock').value,'Stok boyu',.1,50000);
   const length=Math.round((basis+offset)*100)/100;
   if(!Number.isFinite(length)||length<=0)throw Error('Föydeki fark uygulanınca kesim boyu pozitif olmalı.');
   if(length+Number(project.kerf)>stock)throw Error('Kesim boyu ve testere payı stok boyuna sığmıyor.');
   project.parts.push({code,name,length,qty,stock});
   rows('parts');refresh();
   status.textContent=code+' · '+fmt(length)+' mm × '+qty+' profil listesine eklendi.';
  }catch(error){status.textContent=error.message;}
 }
 function importCutRows(){
  const input=$('studioCutPaste'),status=$('studioCutPasteStatus');
  const target=sceneItem($('studioCutTarget').value);
  const current=target?target.production?.parts||[]:project.parts;
  const lines=input.value.trim().split(/\r?\n/).filter(line=>line.trim());
  try{
   if(!lines.length)throw Error('Önce kesim tablosunu yapıştırın.');
   const read=(raw,label,min,max,integer=false)=>{
    const value=String(raw??'').trim();
    if(!/^\d+(?:[.,]\d{1,2})?$/.test(value))throw Error(label+' için 1250 veya 1250,5 gibi bir değer girin.');
    return number(value.replace(',','.'),label,min,max,integer);
   };
   let total=0;
   const imported=lines.map((line,index)=>{
    const [code,name,cut,qty,stock,...extra]=line.split('\t').map(value=>value.trim());
    const label=(index+1)+'. satır';
    if(!code||!name||extra.length)throw Error(label+' · Beş ayrı sütun girin.');
    const length=read(cut,label+' kesim boyu',.1,50000);
    const count=read(qty,label+' adet',1,1000,true);
    const stockLength=read(stock,label+' stok boyu',.1,50000);
    if(length+Number(project.kerf)>stockLength)throw Error(label+' · Kesim ve testere payı stok boyuna sığmıyor.');
    total+=count;
    return {code,name,length,qty:count,stock:stockLength};
   });
   if(total+current.reduce((sum,row)=>sum+(Number(row.qty)||0),0)>3000)throw Error('Bir planda en fazla 3000 parça yerleştirilebilir.');
   if(target)target.production={...target.production,parts:current.concat(imported)};
   else project.parts.push(...imported);
   input.value='';
   rows('parts');
   const table=$('studioProductionSystems');table.replaceChildren();renderProductionSystems(table);
   refresh();
   status.textContent=imported.length+' profil satırı eklendi.';
  }catch(error){status.textContent=error.message;}
 }
 function appendPanelSchedule(parent,model,items){
  if(!items.length)return;
  const supports=ProfilXMontage.hasHandle(model.system),sides=ProfilXMontage.handles(model,items);
  table(parent,['Panel','Hareket',...(supports?['Açma kolu']:[]),'Jaluzi'],items.map(panel=>[
   panel.label,ProfilXMontage.labels[panel.motion],...(supports?[ProfilXMontage.handleLabels[sides.get(panel.id)]]:[]),
   panel.blind?'Isıcam içi jaluzi':'Yok'
  ]));
 }
 function appendProductionSource(parent,model){
  const entry=ProfilXSystemCatalog.model(model);
  if(entry){
   el('p','Kesim föyü · '+ProfilXSystemCatalog.name(entry)+' · '+entry.source,parent);
   if(entry.thermal)el('p','Kasa ve kanat boyları dıştan dışa verilir. Çıta ve donanımlar seçilen montaj detayına göre tamamlanır.'+
    (entry.thermal.glassOffset===null?' Bu kurulumda cam boyu üretici föyünden girilir.':''),parent);
  }
  else if(model.productionSource)el('p','Kesim föyü · '+model.productionSource,parent);
 }
 function sceneProductionRows(item,kind,forReport=false){
  const rows=item.production?.[kind];
  if(Array.isArray(rows)&&rows.length)return rows.filter(row=>row&&typeof row==='object');
  const result=catalogCuts(item,forReport);
  return result?(kind==='parts'?result.parts:[result.glass].filter(Boolean)):[];
 }
 function renderProductionSystems(parent){
  if(!sceneSystems().length)return;
  el('h3','Çizimdeki sistemler',parent);
  table(parent,['Sistem','Marka / seri','Dış en × boy (mm)','İmalat bilgisi'],sceneSystems().map(item=>{
   let state;
   try{
    const count=sceneProductionRows(item,'parts').length;
    state=item.drawingFace||sceneItem(item.productionParent)?'Bağlı kasa · Çizim ve ölçüler dahil':count?count+' profil satırı':'Çizim ve dış ölçüler hazır · Üretici föyüyle tamamlanır';
   }catch(error){state=error.message;}
   return [item.name,item.series||systems[item.system],fmt(item.width)+' × '+fmt(item.height),
    [state,item.production?.warning].filter(Boolean).join(' · ')];
  }));
 }
 function catalogGlass(strict){
  if(project.accessoryOnly||!ProfilXSystemCatalog.model(project)?.cut)return null;
  try{return ProfilXSystemCatalog.calculate(project,panels(),true);}
  catch(error){if(strict)throw error;return null;}
 }
 function catalogCuts(model=project,forReport=false){
  const entry=ProfilXSystemCatalog.model(model);
  if(model.accessoryOnly||!entry?.cut||(!forReport&&!ProfilXSystemCatalog.hasCutStock(model,entry)))return null;
  if(model===project){
   if(project.parts.length&&project.glass.length)return null;
   return ProfilXSystemCatalog.calculate(project,panels(),false,forReport);
  }
  return ProfilXSystemCatalog.calculate({...model,kerf:project.kerf,glassUnit:model.glassUnit||'single'},
   ProfilXMontage.panels(model,sceneDimensions(model)),false,forReport);
 }
 function renderCatalogProduction(){
  const entry=ProfilXSystemCatalog.model(project),box=$('studioProductionCatalog'),link=$('studioCatalogSource');
  box.hidden=!entry||project.accessoryOnly;
  $('studioThermalFormula').hidden=box.hidden||project.system!=='thermal'||Boolean(entry.cut);
  if(box.hidden)return;
  $('studioCatalogTitle').textContent=ProfilXSystemCatalog.name(entry);
  $('studioCatalogStockGroup').hidden=!entry.cut;
  $('studioCatalogStock').value=project.catalogStock||'';
  $('studioCatalogStocks').hidden=!entry.cut;
  const codes=$('studioCatalogCodeStocks');codes.replaceChildren();
  for(const code of ProfilXSystemCatalog.cutCodes(entry)){
   const input=control(codes,code+' stok (mm)',project.catalogStockByCode?.[code]||'',value=>{
    (project.catalogStockByCode??={})[code]=value;updateCatalogStatus();scheduleDraft();
   },null,'number');
   input.min=1;input.max=50000;input.step='0.01';
  }
  link.replaceChildren();
  appendCatalogSource(link,entry);
  if(entry.codes?.length)el('p','Föydeki profil kodları · '+entry.codes.join(', '),link);
  if(entry.thermal)el('p','Kasa ve kanat profilleri dıştan dışa ölçülendirilir. Çıta ve donanım için üretici föyüne bakın.',link);
  updateCatalogStatus();
 }
 function updateCatalogStatus(){
  const entry=ProfilXSystemCatalog.model(project);
  if(!entry)return;
  const status=$('studioCatalogStatus'),preview=$('studioCatalogPreview');
  preview.replaceChildren();preview.hidden=true;
  if(!entry.cut){
   status.textContent='Profil ve cam kesim satırlarını üretici föyüne göre aşağıya girin.';
   return;
  }
  if(project.parts.length&&project.glass.length){
   status.textContent='Rapor girdiğiniz profil ve cam satırlarını kullanacak.';
   return;
  }
  try{
   const draft=catalogCuts(project,true);
   if(draft?.parts.length){preview.hidden=false;profileTable(preview,draft.parts);}
   const data=catalogCuts();
   if(data){
    const glass=data.glass?data.glass.qty+' adet '+data.glass.name:'net ısıcam ölçüsü üretici föyünden girilir';
    status.textContent=data.parts.length+' profil kalemi · '+glass+'. Elle girilen satırlar ilgili listede önceliklidir.';
   }else{
    status.textContent=(draft?draft.parts.length+' profil kalemi hazır. ':'')+'Çubuk optimizasyonu için stok boyunu girin.';
   }
  }catch(error){status.textContent=error.message;}
 }
 function allParts(){
  const base=project.accessoryOnly?[]:project.parts.length?project.parts:catalogCuts()?.parts||[];
  const data=base.map(row=>({...row,origin:'base',source:row.source||project.series}));
  for(const item of sceneSystems()){
   data.push(...sceneProductionRows(item,'parts').map(row=>({...row,origin:item.id,source:row.source||item.series,color:item.color})));
  }
  const accessories=project.layers.flatMap(layer=>ProfilXFabrication.calculate(layer).partList);
  return data.concat(accessories).map(row=>productionPart(row,row.origin,row.source,row.color));
 }
 function productionPart(row,origin,series,color,forReport=false){
  if(!row||!String(row.code||'').trim())throw Error('Profil kodu girin.');
  return {...row,origin,code:String(row.code).trim(),name:String(row.name||'').trim(),source:row.source||series,
   color:row.color||color||project.color,length:number(row.length,'Kesim boyu',.1,50000),
   qty:number(row.qty,'Adet',1,1000,true),stock:forReport&&!(Number(row.stock)>.0&&Number(row.stock)<=50000)
    ?null:number(row.stock,'Stok boyu',.1,50000)};
 }
 function reportRows(item){
  const main=item===project,origin=main?'base':item.id,notes=[];
  const capture=(label,callback)=>{
   try{return callback();}
   catch(error){notes.push(label+' · '+error.message);return [];}
  };
  if(item.accessoryOnly)return {item,parts:[],glass:[],notes};
  const input=capture('Profil',()=>main?(project.parts.length?project.parts:catalogCuts(project,true)?.parts||[]):sceneProductionRows(item,'parts',true));
  const parts=input.flatMap((row,i)=>capture('Profil '+(i+1),()=>[productionPart(row,origin,item.series,item.color,true)]));
  const glassInput=capture('Cam',()=>main?(project.glass.length?project.glass:[catalogGlass(false)].filter(Boolean))
   :item.production?.glass?.length?item.production.glass:ProfilXSystemCatalog.model(item)?.cut
    ?[ProfilXSystemCatalog.calculate({...item,glassUnit:item.glassUnit||'single'},ProfilXMontage.panels(item,sceneDimensions(item)),true)].filter(Boolean):[]);
  const glass=glassInput.flatMap((row,i)=>capture('Cam '+(i+1),()=>{
   const qty=number(row.qty,'Cam adedi',1,1000,true);
   if(Array.isArray(row.outline))return [[row.name,'Şekilli','Şekilli',qty]];
   return [[String(row.name||'Cam'),number(row.width,'Cam eni',.1,100000),number(row.height,'Cam boyu',.1,100000),qty]];
  }));
  return {item,parts,glass,notes};
 }
 function manufacturingImage(parent,title,options){
  const canvas=document.createElement('canvas');
  canvas.width=760;canvas.height=440;
  renderModel(canvas,{},options);
  const shot=el('img',null,parent);
  shot.alt=title;shot.src=jpg(canvas);
 }
 async function renderManufacturingReport(root){
  const main=reportRows(project),scene=sceneSystems().map(reportRows);
  const accessory=project.layers.flatMap(layer=>{
   try{return ProfilXFabrication.calculate(layer).partList.map(row=>productionPart(row,layer.id,accessoryName(layer),layer.profileColor));}
   catch{return [];}
  });
  const finalized=[main,...scene].flatMap(report=>report.parts).concat(accessory);
  const cutRows=[];
  let unplanned=0,plan=[];
  for(const row of finalized){
   if(row.stock&&row.length+Number(project.kerf)<=row.stock+1e-7)cutRows.push(row);
   else unplanned++;
  }
  let planningNote='';
  try{if(cutRows.length)plan=optimize(cutRows);}
  catch(error){planningNote=error.message;}
  const hasDraft=(!project.accessoryOnly&&!main.parts.length)||scene.some(report=>
   !report.item.drawingFace&&!sceneItem(report.item.productionParent)&&!report.parts.length);
  const qualifier=hasDraft&&finalized.length?'Kısmi kesim planı':hasDraft||!finalized.length?'İmalat hazırlık raporu':'İmalat kesim raporu';
  el('p',qualifier+' · Dış ölçüler, açılımlar ve mevcut imalat kalemleri',root);
  renderProductionSystems(root);
  if(scene.length||project.accessoryOnly)manufacturingImage(root,'Montaj yerleşimi',{angle:-.50,pitch:defaultPitch,zoom:1,backdrop:false});
  for(const {item,parts,glass,notes} of [main,...scene]){
   if(item.accessoryOnly)continue;
   const isMain=item===project,roof=roofs.has(item.system);
   el('h2',isMain?systems[project.system]:item.name,root);
   const items=isMain?panels():ProfilXMontage.panels(item,sceneDimensions(item));
   const measures=[['Dış en',fmt(Number(item.width))+' mm'],['Dış boy',fmt(Number(item.height))+' mm']];
   if(roof)measures.push(['Derinlik',fmt(Number(item.depth))+' mm']);
   measures.push(['Marka / seri',item.series||'Belirtilmedi'],['Panel / kanat',items.length]);
   table(root,['Ölçü ve donanım','Değer'],measures);
   manufacturingImage(root,item.name||systems[item.system],{assemblyId:isMain?'main':item.id,
    angle:roof?-.52:0,pitch:roof?defaultPitch:0,zoom:1,backdrop:false});
   appendPanelSchedule(root,item,items);
   appendProductionSource(root,item);
   if(item.drawingWarning||item.production?.warning)el('p',item.drawingWarning||item.production.warning,root);
   if(parts.length){el('h3','Profil kesim listesi',root);profileTable(root,parts);}
   else if(!item.drawingFace&&!sceneItem(item.productionParent))
    el('p','Dış ölçüler çizimden alındı. Net profil kesimleri bu kurulumun üretici föyüyle tamamlanır.',root);
   if(glass.length)table(root,['Cam tipi / işaret','Net en (mm)','Net boy (mm)','Adet'],glass);
   notes.forEach(note=>el('p',note,root));
  }
  project.layers.forEach(layer=>appendLayerCut(root,layer));
  if(!project.accessoryOnly&&isScreen(project.system)&&project.screenMesh){
   if(validScreenMesh()){
    el('h3','Tül ölçüsü',root);
    table(root,['Net en (mm)','Net boy (mm)','Adet'],[[project.screenMesh.width,project.screenMesh.height,project.screenMesh.qty]]);
   }else el('p','Güncel tül ölçüleri için kasa ve tül hesabını çalıştırın.',root);
  }
  if(unplanned)el('p',unplanned+' profil satırı çubuk yerleşimi bekliyor. Stok boyu eksik veya kesim için yetersiz.',root);
  if(planningNote)el('p','Çubuk planı · '+planningNote,root);
  if(plan.length)printBars(root,plan);
  else el('p','Çubuk planı için net profil kesimleri ve stok boyları gerekir.',root);
  const images=[...root.querySelectorAll('img')].filter(img=>img.decode);
  let timeout;
  await Promise.race([
   Promise.allSettled(images.map(img=>img.decode())),
   new Promise(resolve=>{timeout=setTimeout(resolve,700);})
  ]);
  clearTimeout(timeout);
 }
 function printBars(parent,plan){
  el('h2','Çubuk optimizasyonu',parent);
  const legend=el('p',null,parent);
  for(const [style,label] of [['cut','Kesilen profil'],['rest','Kalan profil'],['kerf','Testere payı']]){
   const swatch=el('span',null,legend);swatch.className='studio-key studio-'+style;
   legend.append(document.createTextNode(label));
  }
  const sum=plan.reduce((totals,bar)=>{
   totals.stock+=bar.stock;
   totals.pieces+=bar.cuts.length;
   totals.kerf+=bar.cuts.length*bar.kerf;
   totals.left+=bar.left;
   return totals;
  },{stock:0,pieces:0,kerf:0,left:0});
  el('p',plan.length+' stok çubuğu · '+sum.pieces+' parça · '+fmt(sum.stock)+' mm toplam stok · '+fmt(sum.kerf)+' mm testere kaybı · '+fmt(sum.left)+' mm kalan',parent);
  for(const {code,stock,index,cuts,left,kerf,color,source,optimal} of plan){
   const row=el('div',null,parent);row.className='studio-bar';
   el('div',[source,code,color,index+'. çubuk',fmt(stock)+' mm',optimal?'Asgari stok adedi':'Bulunan yerleşim'].filter(Boolean).join(' · '),row);
   const track=el('div',null,row);track.className='studio-bar-track';
   const segment=(style,length)=>{
    if(length<=0)return;
    const block=el('span',null,track);block.className='studio-'+style;block.style.flexBasis=(100*length/stock)+'%';
   };
   for(const cut of cuts){segment('cut',cut);segment('kerf',kerf);}
   segment('rest',left);
   el('div','Kesim sırası '+cuts.map(fmt).join(' + ')+' mm · Kalan '+fmt(left)+' mm',row);
  }
 }
 function projectBounds(){
  const dim=dims();
  if(!project.accessoryOnly||!project.layers.length)return {w:dim.w,h:dim.h,d:dim.d,x:0,y:0};
  const active=project.layers.filter(layer=>layer.visible!==false);
  const layers=active.length?active:project.layers;
  const x=Math.min(...layers.map(layer=>Number(layer.x)/1000));
  const y=Math.min(...layers.map(layer=>Number(layer.y)/1000));
  return {x,y,w:Math.max(.1,...layers.map(layer=>(Number(layer.x)+Number(layer.width))/1000-x)),
   h:Math.max(.1,...layers.map(layer=>(Number(layer.y)+Number(layer.height))/1000-y)),d:.09};
 }
 const sizeCaption=()=>project.accessoryOnly&&project.layers.some(layer=>layer.catalog==='windhager')?'Çizim alanı':'Dış ölçü';
 function projectSize(){
  const b=projectBounds();
  return fmt(b.w*1000)+' × '+fmt(b.h*1000)+' mm'+(!project.accessoryOnly&&roofs.has(project.system)?' · derinlik '+fmt(b.d*1000)+' mm':'');
 }
 function accessorySummary(layer){
  const spec=ProfilXFabrication.get(layer.catalog);
  const measurement=spec.id==='windhager'?'Net montaj açıklığı':'Dış ölçü';
  const codes=spec.parts.map((item,i)=>layer.parts[i]?.use===false?'':layer.parts[i]?.code||item.code).filter(Boolean);
  return spec.brand+' '+spec.model+' · '+measurement+' '+fmt(Number(layer.width))+' × '+fmt(Number(layer.height))+' mm'+
   ' · Profil '+layer.profileColor.toUpperCase()+' · '+layer.fabric+' '+layer.fabricColor.toUpperCase()+
   ' · '+ProfilXFabrication.motionLabels[layer.direction]+(codes.length?' · '+[...new Set(codes)].join(', '):'');
 }
 function baseSummary(){
  const panelCount=panels().filter(item=>item.blind).length;
  return (project.series?project.series+' · ':'')+projectSize()+' · Profil '+project.color.toUpperCase()+
   (isScreen(project.system)?'':' · Cam '+glassFinish().name+' · '+(project.glassUnit==='insulated'?'Isıcam':'Tek cam')+
   ' · '+(panelCount?panelCount+' jaluzili panel':'Jaluzi yok'));
 }
 function baseMaterialDescriptions(max=6){
  const details=new Map();
  for(const part of project.parts){
   const code=String(part.code||'').trim(), name=String(part.name||'').trim();
   if(!code&&!name)continue;
   const key=JSON.stringify([code,name]);
   details.set(key,(details.get(key)||0)+(Number(part.qty)||0));
  }
  const result=[...details].slice(0,max).map(([key,qty])=>{
   const [code,name]=JSON.parse(key);
   return ['Profil',code,name,project.color.toUpperCase(),fmt(qty)+' adet'].filter(Boolean).join(' · ');
  });
  if(details.size>max)result.push('Diğer profil kalemleri imalat PDF’sinde yer alır.');
  return result;
 }
 function quoteLines(){
  const base=project.accessoryOnly?[]:[{id:'base',name:systems[project.system],description:baseSummary(),qty:1}];
  return base.concat(project.layers.map(layer=>({id:layer.id,name:accessoryName(layer),description:accessorySummary(layer),qty:layer.qty})),
   project.quote.extras.map(item=>({id:item.id,name:item.name,description:item.description,qty:item.qty,extra:item})));
 }
 const currency=(cents,code=project.quote.currency)=>new Intl.NumberFormat('tr-TR',{style:'currency',currency:code}).format(cents/100);
 function quoteData(required){
  const config=project.quote,lines=quoteLines();
  if(!lines.some(item=>config.prices[item.id]!==''&&config.prices[item.id]!=null)){
   if(required)throw Error('Teklif için en az bir fiyat girin.');
   return null;
  }
  const ready=lines.map(row=>{
   if(!row.name.trim())throw Error('Fiyat kaleminin adını girin.');
   if(config.prices[row.id]===''||config.prices[row.id]==null)throw Error(row.name+' için birim fiyatı girin. Ücretsiz kalem için 0 yazın.');
   return {name:row.name.trim().slice(0,120),description:row.description.slice(0,500),qty:number(row.qty,'Fiyat kalemi adedi',1,999,true),
    price:Math.round(number(config.prices[row.id],'Birim fiyat',0,10000000)*100)};
  });
  return {currency:config.currency,rate:Math.round(number(config.vat,'KDV oranı',0,100)*100),included:config.included,lines:ready};
 }
 function quoteTotal(){
  const target=$('studioQuoteTotal');
  try{
   const data=quoteData(false);
   if(!data){target.textContent='Teklif hazırlamak için birim fiyatları girin.';return;}
   const result=ProfilXFabrication.totals(data.lines,data.rate,data.included);
   target.textContent='Matrah '+currency(result.net)+' · KDV '+currency(result.vat)+' · Genel toplam '+currency(result.total);
  }catch(error){target.textContent=error.message;}
 }
 function renderQuote(){
  const config=project.quote;
  $('studioQuoteCurrency').value=config.currency;$('studioQuoteVatMode').value=config.included?'included':'excluded';
  $('studioQuoteVat').value=config.vat;
  const target=$('studioQuoteLines');target.replaceChildren();
  for(const row of quoteLines()){
   const line=el('fieldset',null,target);line.className='studio-accessory';el('legend',row.name||'Ek fiyat kalemi',line);
   const grid=el('div',null,line);grid.className='grid';
   if(row.extra){
    for(const [k,label] of [['name','Kalem adı'],['description','Açıklama'],['qty','Adet']])
     control(grid,label,row[k],value=>{row.extra[k]=value;quoteTotal();},null,k==='qty'?'number':'text');
    const b=el('button','Fiyat kalemini kaldır',line);b.type='button';
    b.onclick=()=>{config.extras=config.extras.filter(item=>item!==row.extra);delete config.prices[row.id];renderQuote();};
   }else el('p',row.description+' · '+row.qty+' adet',line);
   control(grid,'Birim fiyat',config.prices[row.id],value=>{config.prices[row.id]=value;quoteTotal();},null,'number');
  }
  quoteTotal();
 }
 function printQuote(parent,data){
  const totals=ProfilXFabrication.totals(data.lines,data.rate,data.included), money=value=>currency(value,data.currency);
  el('h2','Fiyat teklifi',parent);
  el('p',(data.included?'Birim fiyatlar KDV dahil':'Birim fiyatlar KDV hariç')+' · KDV %'+fmt(data.rate/100),parent);
  table(parent,['Sistem / kalem','Ölçü ve malzeme','Adet','Birim fiyat','Tutar'],
   data.lines.map(item=>[item.name,item.description,item.qty,money(item.price),money(item.qty*item.price)]));
  el('p','Matrah '+money(totals.net)+' · KDV '+money(totals.vat)+' · Genel toplam '+money(totals.total),parent);
 }
 let feedbackOpen=false,feedbackTimer=0,feedbackGeneration=0,feedbackRows=[],feedbackMore=false;
 const feedbackDate=new Intl.DateTimeFormat('tr-TR',{dateStyle:'medium',timeStyle:'short'});
 function presentFeedback(unread){
  const container=$('feedbackList');container.replaceChildren();
  $('feedbackCount').textContent=unread?'('+unread+')':'';
  $('feedbackMore').hidden=!feedbackMore;
  $('feedbackRead').disabled=!feedbackRows.some(item=>!item.seen);
  for(const item of feedbackRows){
   const card=el('article',null,container);card.className='feedback-card'+(item.seen?'':' is-unread');
   el('h3',item.title,card);
   el('p',item.decision==='approved'?'Müşteri projeyi onayladı.':'Müşteri değişiklik istedi.',card);
   const date=el('time',feedbackDate.format(new Date(item.created*1000)),card);
   date.dateTime=new Date(item.created*1000).toISOString();
   const actions=el('div',null,card);actions.className='actions';
   if(item.decision==='approved'){
    const production=el('button','İmalata geç',actions);production.type='button';
    production.onclick=()=>feedbackAction(production,()=>openApprovedProduction(item));
   }
   const remove=el('button','Bildirimi sil',actions);remove.type='button';
   remove.onclick=()=>feedbackAction(remove,async()=>{
    if(!window.confirm('Bu bildirim silinsin mi?'))return;
    const reply=await request('feedback',{operation:'remove',token:item.token});
    if(!reply.ok)throw Error('Bildirim silinemedi.');
    await loadFeedback();
   });
  }
  $('feedbackStatus').textContent=feedbackRows.length?'':'Henüz müşteri geri bildirimi yok.';
 }
 async function feedbackAction(button,action){
  button.disabled=true;
  try{await action();}
  catch(error){if(feedbackOpen)$('feedbackStatus').textContent=error.message;}
  finally{button.disabled=false;}
 }

 async function savedApprovedSnapshot(token){
  if(window.ProfilX?.studioApprovedProject){
   return new Promise((resolve,reject)=>{
    const id=String(++requestId);
    const timer=setTimeout(()=>{requests.delete(id);reject(Error('Geçmiş kaydı okunamadı.'));},10000);
    requests.set(id,(value,error)=>{clearTimeout(timer);if(error)reject(Error(error));else resolve(value);});
    window.ProfilX.studioApprovedProject(id,token);
   });
  }
  if(window.ProfilX)return null;
  const prefix=await webProjectPrefix();
  for(const key of Object.keys(localStorage).filter(key=>key.startsWith(prefix))){
   try{
    const approval=JSON.parse(localStorage.getItem(key))?.approval;
    if(approval?.token===token&&typeof approval.fingerprint==='string')return approval.fingerprint;
   }catch(error){/* Skip unreadable legacy records. */}
  }
  return null;
 }

 async function openApprovedProduction(item){
  const result=await request('feedback',{operation:'production',token:item.token});
  if(!result.approved)throw Error('Bu bildirimin proje onayı doğrulanamadı.');
  const snapshot=result.snapshot||await savedApprovedSnapshot(item.token);
  if(!feedbackOpen)return;
  if(!snapshot)throw Error('Bu eski bildirimin onaylı çizimi bulunamadı. Çizimin kaydedildiği cihazdaki Geçmiş bölümünü kontrol edin.');
  const state=JSON.parse(snapshot);
  if(!state||!systems[state.system])throw Error('Onaylı çizim açılamadı.');
  const approval={token:item.token,status:'approved',decidedAt:item.created,url:result.url};
  openProject({...state,approval},4);
  request('feedback-read',{tokens:[item.token]}).catch(()=>{});
 }

 async function loadFeedback(append=false){
  const generation=++feedbackGeneration, offset=append?feedbackRows.length:0;
  try{
   const data=await request('feedback',{offset});
   if(generation!==feedbackGeneration||!feedbackOpen)return;
   feedbackRows=append?feedbackRows.concat(data.entries.filter(row=>!feedbackRows.some(current=>current.token===row.token))):data.entries;
   feedbackMore=data.more;presentFeedback(data.unread);
  }catch(error){
   if(generation===feedbackGeneration&&feedbackOpen)$('feedbackStatus').textContent=error.message;
  }
 }
 function openFeedback(){
  feedbackOpen=true;feedbackRows=[];feedbackMore=false;
  $('feedbackList').replaceChildren();$('feedbackStatus').textContent='Bildirimler yükleniyor…';
  $('feedbackRead').disabled=true;$('feedbackMore').hidden=true;
  clearInterval(feedbackTimer);loadFeedback();
  feedbackTimer=setInterval(()=>{if(!document.hidden&&feedbackRows.length<=30)loadFeedback();},25000);
 }
 function leaveFeedback(){
  feedbackOpen=false;feedbackGeneration++;clearInterval(feedbackTimer);
  feedbackRows=[];$('feedbackList').replaceChildren();
 }
 async function markFeedback(){
  const tokens=feedbackRows.filter(item=>!item.seen).slice(0,30).map(item=>item.token);
  if(!tokens.length)return;
  try{await request('feedback-read',{tokens});if(feedbackOpen)await loadFeedback();}
  catch(error){$('feedbackStatus').textContent=error.message;}
 }
 let syncStudioColor,syncLiveColor,syncSceneColor,syncCladdingColor;
 function init(){
  const speed=$('studioMotionSpeed');
  try{
   const saved=localStorage.getItem('profilx-motion-speed');
   if([...speed.options].some(option=>option.value===saved))playbackRate=Number(saved);
  }catch{}
  speed.value=String(playbackRate);
  speed.onchange=()=>{
   playbackRate=Number(speed.value);
   try{localStorage.setItem('profilx-motion-speed',speed.value);}catch{}
  };
  $('studioMotionPause').onclick=()=>{playbackPaused=!playbackPaused;updatePlaybackControl();};
  $('studioMotionPosition').oninput=event=>perform(()=>seekMechanism(Number(event.target.value)/100));
  $('studioCatalogStock').oninput=event=>{project.catalogStock=event.target.value;updateCatalogStatus();scheduleDraft();};
  $('studioLoadCuts').onclick=importCutRows;
  $('studioThermalFormulaAdd').onclick=addThermalFormulaCut;
  $('studioSceneStock').oninput=event=>{
   const item=sceneItem(selectedSystem);
   if(item){item.catalogStock=event.target.value;scheduleDraft();}
  };
  syncCladdingColor=attachColorCode($('studioCladding'),'Özel kompozit rengi');
  $('studioCladding').oninput=()=>{project.claddingColor=$('studioCladding').value;refresh();};
  syncStudioColor=attachColorCode($('studioColor'),'Özel profil veya kompozit rengi');
  syncLiveColor=attachColorCode($('studioLiveProfileColor'),'Özel 3B profil rengi');
  document.addEventListener('visibilitychange',()=>{if(document.hidden)flushDraft();});
  window.addEventListener('pagehide',flushDraft);
  syncSceneColor=attachColorCode($('studioSceneColor'),'Özel sistem rengi');
  attachColorCode($('studioPlacementColor'),'Özel profil rengi');
  $('studioExample').onchange=()=>perform(applyExample);
  ProjectTools.mount($('studioClearanceBody'),()=>{
   const {w}=dims();
   return {index:1,title:project.name,d:{w:w*1000},frame:{
    saved:{screen:project.slidingClearance},save:values=>{project.slidingClearance=values.screen;}
   }};
  },['screen']);
  $('feedbackReload').onclick=()=>loadFeedback();
  $('feedbackMore').onclick=()=>loadFeedback(true);
  $('feedbackRead').onclick=markFeedback;
  const select=$('studioSystem');
  const groups=[
   ['Cam ve balkon',['folding','sliding','guillotine','vertiflexTwin','tam','wind']],
   ['Çatı ve gölgeleme',['pergola','glassRoof','bio']],
   ['Doğrama',['aldox','c60','pvc','thermal']],
   ['Sineklik',['screenFixed','screenSlide','screenHinged','screenPleated','screenRoll']],
   ['Kaplama',['composite']]
  ];
  for(const [name,keys] of groups){
   const group=el('optgroup',null,select);group.label=name;
   for(const key of keys)el('option',systems[key],group).value=key;
  }
  for(const target of [$('studioGlassColor'),$('studioLiveGlassColor')]){
   for(const [value,finish] of Object.entries(glazing))el('option',finish.name,target).value=value;
   el('option','Özel renk',target).value='custom';
  }
  $('studioSceneType').replaceChildren(...[...select.children].map(node=>node.cloneNode(true)));
  for(const [value,finish] of Object.entries(glazing))el('option',finish.name,$('studioSceneGlass')).value=value;
  const profileSelect=$('studioTwinProfile');
  for(const [key,name] of Object.entries(ProfilXVertiflexTwin.names)){
   const option=el('option',name,profileSelect);option.value=key;option.hidden=key==='37x127'||key==='motorSeal';
  }
  profileSelect.onchange=()=>renderPreviews();
  initSceneEditor();
  const redrawTambalkon=()=>{if(project)perform(renderPreviews);};
  compactTambalkon.addEventListener('change',redrawTambalkon);
  tambalkonLandscape.onload=redrawTambalkon;
  tambalkonLandscape.src='ProfilX-Tambalkon-DisMekan.webp';
  for(const [key,id] of Object.entries(fields))$(id).oninput=async()=>{
   const value=$(id).value;
   if(key==='system'&&project.system!==value){
    if(isDealerDesign({system:value})&&!dealerVerified){
     const owner=project;
     $(id).value=project.system;
     if(!await authorizeDesign({system:value},owner)||project!==owner)return;
    }
    if((project.parts.length||project.glass.length||project.screenMesh)
      &&!window.confirm('Sistem değişince bu projedeki imalat satırları temizlenecek. Devam edilsin mi?')){
     $(id).value=project.system;return;
    }
    project.panelSetup={};project.parts=[];project.glass=[];project.screenSizing={};project.screenMesh=null;
    project.source='';selectedPane=0;resetMotion();
    if(isScreen(value)){project.panels=1;project.layoutRows=1;}
    if(ProfilXMontage.linkedGiyotin(value)){
     project.panels=3;project.glassUnit='insulated';
     if(value==='vertiflexTwin'&&project.color==='#3e4b53')project.color='#a4aeb2';
    }
    project[key]=value;renderState();return;
   }
   project[key]=value;
   if(key==='color'||key==='glassColor')syncTambalkonColors();
   if(key==='customer'&&project.customerId){project.customerId='';whatsAppPrepared=null;}
   if(studioStep===1)renderPanelSetup();
   refresh();
  };
  const action=(id,fn)=>{$(id).onclick=async()=>{
   const button=$(id);button.disabled=true;
   try{await fn();}catch(error){status(error.message);}finally{button.disabled=false;refresh();}
  };};
  async function goToStep(step){
   const owner=project;
   if(step===2&&(!await authorizeDesign(owner,owner)||project!==owner))return;
   setStep(step);
  }
  for(const button of document.querySelectorAll('[data-studio-step], [data-studio-jump]'))
   button.onclick=()=>goToStep(Number(button.dataset.studioStep??button.dataset.studioJump)).catch(error=>status(error.message));
  action('studioPrevious',()=>goToStep(studioStep-1));
  action('studioNext',()=>goToStep(studioStep+1));
  action('studioAllFixed',()=>setEveryPanel(()=>({motion:'fixed',blind:false})));
  action('studioResetPanels',()=>{project.panelSetup={};resetMotion();renderPanelSetup();});
  action('studioAllBlinds',()=>setEveryPanel(panel=>({motion:panel.motion,blind:true})));
  action('studioLiveStart',startLiveCamera);
  action('studioLiveStop',()=>{if(clipJob&&$('studioClipMode').value==='camera')readyClip();stopLiveCamera();});
  action('studioOpenAll',()=>movePanels(panels().filter(panel=>panel.motion!=='fixed').map(panel=>panel.id),1));
  action('studioCloseAll',()=>movePanels(panels().filter(panel=>panel.motion!=='fixed').map(panel=>panel.id),0));
  action('studioPlayMotion',playCycle);
  $('studioCleanOpen').onclick=()=>perform(()=>moveCleaning(1));
  $('studioCleanClose').onclick=()=>perform(()=>moveCleaning(0));
  $('studioRecordCleaning').onchange=()=>perform(motionSettingsChanged);
  $('studioGlassVisibility').onchange=()=>{
   try{
    motionSettingsChanged();
    if($('studioGlassVisibility').value==='hidden')project.glassVisibility='hidden';
    else delete project.glassVisibility;
    refresh();
   }catch(error){syncTambalkonColors();status(error.message);}
  };
  for(const [id,key] of [['studioLiveProfileColor','color'],['studioLiveGlassColor','glassColor'],
   ['studioCustomGlassColor','glassTintColor'],['studioInitialCustomGlass','glassTintColor']]){
   $(id).oninput=()=>perform(()=>{
    const value=$(id).value;
    motionSettingsChanged();
    project[key]=value;
    if(fields[key])$(fields[key]).value=value;
    syncTambalkonColors();refresh();
   });
  }
  action('studioBlindMotion',()=>setBlind(panels().filter(panel=>panel.blind).map(panel=>panel.id)));
  action('studioBlindTilt',()=>setBlind(panels().filter(panel=>panel.blind).map(panel=>panel.id),true));
  $('studioRecordClip').onclick=()=>recordClip().catch(error=>{$('studioClipStatus').textContent=error.message;});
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
  action('studioAddScreen',()=>addLayer('screen'));
  action('studioAddZip',()=>addLayer('zip'));
  $('studioLayerSelect').onchange=renderLayerEditor;
  $('studioSavedAccessory').onfocus=()=>accessoryOptions().catch(error=>status(error.message));
  action('studioImportAccessory',importAccessory);
  $('studioAccessoryOnly').onchange=()=>{
   project.accessoryOnly=$('studioAccessoryOnly').checked&&project.layers.length>0;
   renderSceneEditor();
   $('studioAccessoryOnly').checked=project.accessoryOnly;
   if(!project.layers.length)status('Önce sineklik veya ZIP perde çizimi ekleyin.');
   refresh();
  };
  $('studioQuoteCurrency').onchange=()=>{project.quote.currency=$('studioQuoteCurrency').value;refresh();};
  $('studioQuoteVatMode').onchange=()=>{project.quote.included=$('studioQuoteVatMode').value==='included';refresh();};
  $('studioQuoteVat').oninput=()=>{project.quote.vat=$('studioQuoteVat').value;refresh();};
  action('studioQuoteAdd',()=>{
   if(project.quote.extras.length>=20)throw Error('En fazla 20 ek fiyat kalemi ekleyebilirsiniz.');
   project.quote.extras.push({id:newId(),name:'',description:'',qty:1});renderQuote();
  });
  action('studioQuotePdf',()=>print('quote'));
  action('studioToQuote',()=>setStep(3));
  action('studioSave',save);
  $('studioDrawing').onfocus=()=>drawingOptions().catch(error=>{$('studioDrawingStatus').textContent=error.message;});
  action('studioDrawFromSaved',openSavedDrawingEditor);
  action('studioAddSlidingPleat',()=>{
   addLayer('screen');
   const layer=project.layers.at(-1);
   layer.width=Number(project.width);layer.height=Number(project.height);layer.z=110;layer.direction='right';
   renderLayerList(layer.id);refresh();
  });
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
  const photoSurface=$('studioPhotoCanvas');
  photoSurface.onclick=event=>{
   if(!image||project.corners.length===4)return;
   const next=project.corners.concat([photoPoint(event)]);
   try{if(next.length===4)ProfilXFabrication.projection(next);project.corners=next;renderPhoto();}
   catch(error){$('studioMeasureStatus').textContent=error.message;}
  };
  photoSurface.onpointerdown=event=>{
   if(!image||project.corners.length!==4)return;
   const point=photoPoint(event);
   const index=project.corners.findIndex(([x,y])=>Math.hypot((x-point[0])*photoSurface.clientWidth,(y-point[1])*photoSurface.clientHeight)<25);
   if(index<0)return;
   photoCornerDrag=index;photoSurface.setPointerCapture(event.pointerId);
  };
  photoSurface.onpointermove=event=>{
   if(photoCornerDrag===null||!image||project.corners.length!==4)return;
   const next=project.corners.map((point,index)=>index===photoCornerDrag?photoPoint(event):point);
   try{ProfilXFabrication.projection(next);project.corners=next;renderPhoto();}catch(error){$('studioMeasureStatus').textContent=error.message;}
  };
  photoSurface.onpointerup=photoSurface.onpointercancel=()=>{photoCornerDrag=null;};
  $('studioMotionScope').onchange=()=>{
   try{motionSettingsChanged();project.motionScope=$('studioMotionScope').value;renderSequence();}
   catch(error){$('studioMotionScope').value=project.motionScope;status(error.message);}
  };
  $('studioMotionOrder').onchange=()=>{
   try{motionSettingsChanged();project.motionOrder=$('studioMotionOrder').value;renderSequence();}
   catch(error){$('studioMotionOrder').value=project.motionOrder;status(error.message);}
  };
  $('studioProfileSource').onchange=()=>{profileSource=$('studioProfileSource').value;};
  $('studioProfileSelected').onchange=()=>{selectedProfile=$('studioProfileSelected').value;renderPlacement();renderPreviews();};
  action('studioPlaceProfile',placeProfile);
  action('studioRemoveProfile',()=>{
   motionSettingsChanged();
   project.profilePlacements=project.profilePlacements.filter(item=>item.id!==selectedProfile);
   selectedProfile='';renderPlacement();renderPreviews();
  });
  for(const [key,id] of Object.entries(placementFields))$(id).onchange=()=>{
   try{setPlacement(key,$(id).value);}catch(error){status(error.message);renderPlacement();}
  };
  const canvas=$('studioModel');
  const canvasPoint=event=>{
   const rect=canvas.getBoundingClientRect();
   return [(event.clientX-rect.left)*canvas.width/rect.width,(event.clientY-rect.top)*canvas.height/rect.height];
  };
  const touchPoints=new Map();
  const pinchDistance=()=>{
   const [[x1,y1],[x2,y2]]=touchPoints.values();
   return Math.hypot(x1-x2,y1-y2);
  };
  canvas.onpointerdown=event=>{
   if(event.pointerType==='touch'&&touchPoints.size<2&&!dragging?.system&&!dragging?.profile){
    touchPoints.set(event.pointerId,[event.clientX,event.clientY]);
    if(touchPoints.size===2){
     if(dragging)dragging.moved=true;
     canvas.setPointerCapture(event.pointerId);return;
    }
   }
   if(dragging)return;
   const point=canvasPoint(event),hit=hitModel(...point);
   if(moveSystem&&hit?.kind==='system'){
    if(clipJob){status('Video kaydı bitince sistemi taşıyabilirsiniz.');return;}
    selectSceneSystem(hit.id);
    if(Math.abs(modelView.c)<.25||modelView.cp<.25){drawAngle=0;drawPitch=defaultPitch;renderPreviews();}
    const pose=scenePose(hit.id);
    dragging={pointer:event.pointerId,system:hit.id,origin:[pose.x,pose.y],point,view:modelView,moved:false};
   }else if(hit?.kind==='profile'){
    if(clipJob){status('Video kaydı bitince profili taşıyabilirsiniz.');return;}
    selectedProfile=hit.id;
    $('studioProfileEditor').open=true;
    renderPlacement();
    const item=placed();
    if(!item)return;
    const angle=scenePose('main').angle*Math.PI/180;
    if(Math.abs(Math.cos(drawAngle-angle))<.25||modelView.cp<.25){
     drawAngle=angle;drawPitch=defaultPitch;renderPreviews();
     $('studioProfileStatus').textContent='Ön görünüm açıldı. Profili yeniden tutup sürükleyin.';return;
    }
    dragging={pointer:event.pointerId,profile:item,origin:[item.x,item.y],point,view:modelView,moved:false};
    renderPreviews();
   }else dragging={pointer:event.pointerId,start:[event.clientX,event.clientY],last:[event.clientX,event.clientY],moved:false};
   canvas.setPointerCapture(event.pointerId);
  };
  canvas.onpointermove=event=>{
   if(touchPoints.has(event.pointerId)){
    const previous=touchPoints.size===2?pinchDistance():0;
    touchPoints.set(event.pointerId,[event.clientX,event.clientY]);
    if(previous>1){
     modelZoom=Math.max(.55,Math.min(2.5,modelZoom*pinchDistance()/previous));
     renderPreviews();return;
    }
   }
   if(!dragging||dragging.pointer!==event.pointerId)return;
   if(dragging.profile||dragging.system){
    const [screenX,screenY]=canvasPoint(event),[startX,startY]=dragging.point,{scale,cp,sp}=dragging.view;
    const angle=drawAngle-(dragging.profile?scenePose('main').angle*Math.PI/180:0);
    const c=Math.cos(angle),s=Math.sin(angle);
    if(!dragging.moved&&Math.hypot(screenX-startX,screenY-startY)<4)return;
    if(!dragging.moved)motionSettingsChanged();
    dragging.moved=true;
    const dx=(screenX-startX)/(scale*c);
    const dy=(sp*s*dx-(screenY-startY)/scale)/cp;
    if(dragging.system){
     const pose={...scenePose(dragging.system),x:clampScene(dragging.origin[0]+dx*1000),y:clampScene(dragging.origin[1]+dy*1000)};
     setScenePose(dragging.system,pose);
     $('studioSceneX').value=pose.x;$('studioSceneY').value=pose.y;
     renderPreviews();return;
    }
    const xy=value=>Math.round(Math.max(-50000,Math.min(100000,value)));
    const item=dragging.profile;
    item.x=xy(dragging.origin[0]+dx*1000);item.y=xy(dragging.origin[1]+dy*1000);
    $('studioPlacementX').value=item.x;$('studioPlacementY').value=item.y;
    renderPreviews();return;
   }
   const [startX,startY]=dragging.start,[lastX,lastY]=dragging.last;
   if(Math.hypot(event.clientX-startX,event.clientY-startY)>5)dragging.moved=true;
   if(dragging.moved){
    drawAngle-=(event.clientX-lastX)/160;
    drawPitch=clampPitch(drawPitch-(event.clientY-lastY)/160);
    renderPreviews();
   }
   dragging.last=[event.clientX,event.clientY];
  };
  function finishModelPointer(event,activate){
   const wasPinching=touchPoints.has(event.pointerId)&&touchPoints.size===2;
   touchPoints.delete(event.pointerId);
   if(wasPinching&&dragging){
    const next=touchPoints.entries().next().value;
    if(next){dragging={pointer:next[0],start:next[1],last:next[1],moved:true};return;}
   }
   if(!dragging||dragging.pointer!==event.pointerId)return;
   const previous=dragging;dragging=null;
   if(previous.profile||previous.system){renderSceneEditor();renderPreviews();if(previous.moved)flushDraft();return;}
   if(!activate||previous.moved)return;
   const hit=hitModel(...canvasPoint(event));
   if(hit?.kind==='layer')perform(()=>toggleLayer(hit.id));
   else if(hit?.kind==='panel')perform(()=>togglePanel(hit.id));
   else if(hit?.kind==='system')selectSceneSystem(hit.id);
  }
  canvas.onpointerup=event=>finishModelPointer(event,true);
  canvas.onpointercancel=canvas.onlostpointercapture=event=>finishModelPointer(event,false);
  action('studioRotate',()=>{drawAngle-=Math.PI/4;renderPreviews();});
  canvas.addEventListener('wheel',event=>{
   event.preventDefault();
   modelZoom=Math.max(.55,Math.min(2.5,modelZoom*Math.exp(-event.deltaY*.002)));
   renderPreviews();
  },{passive:false});
  function orient(yaw,pitch){
   drawAngle=yaw;drawPitch=pitch;modelZoom=1;renderPreviews();
  }
  action('studioMotionInterior',()=>{
   const angle=scenePose(selectedSystem).angle*Math.PI/180;
   orient(angle-.58,defaultPitch);
  });
  action('studioFront',()=>orient(0,0));
  action('studioRear',()=>orient(Math.PI,0));
  action('studioTop',()=>orient(0,-pitchLimit));
  action('studioBottom',()=>orient(0,pitchLimit));
  action('studioOrbitReset',()=>orient(-.52,defaultPitch));
  canvas.addEventListener('keydown',event=>{
   const delta={ArrowLeft:[.16,0],ArrowRight:[-.16,0],ArrowUp:[0,.16],ArrowDown:[0,-.16]}[event.key];
   if(!delta)return;
   event.preventDefault();
   drawAngle+=delta[0];drawPitch=clampPitch(drawPitch+delta[1]);renderPreviews();
  });
  action('studioZoomIn',()=>{modelZoom=Math.min(2.5,modelZoom*1.22);renderPreviews();});
  action('studioZoomOut',()=>{modelZoom=Math.max(.55,modelZoom/1.22);renderPreviews();});
  action('studioAddProfile',()=>{project.parts.push({code:'',name:'',length:'',qty:1,stock:''});rows('parts');});
  action('studioAddGlass',()=>{project.glass.push({name:'',width:'',height:'',qty:1});rows('glass');});
  action('studioProposal',()=>print('proposal'));
  action('studioGlassPdf',()=>print('glass'));
  action('studioProductionPdf',async()=>{
   const notice=$('studioProductionNotice');
   notice.textContent='PDF hazırlanıyor…';
   try{await print('parts');notice.textContent='PDF çıktısı hazır.';}
   catch(error){notice.textContent=error.message;throw error;}
  });
  action('studioDrawingPdf',()=>print('proposal'));
  $('studioCustomerSearch').oninput=()=>{
   customerTicket++;clearTimeout(customerTimer);
   customerTimer=setTimeout(refreshCustomerChoices,250);
  };
  $('studioCustomerSelect').onchange=chooseCustomer;
  action('studioWhatsApp',shareCustomerWhatsApp);
  action('studioPublish',publish);action('studioCheck',check);action('studioShare',share);action('studioRevoke',revoke);action('studioAr',ar);
  $('studioArLaunch').hidden=true;
  window.addEventListener('afterprint',()=>document.body.classList.remove('studio-print'));
 }
 function photo(base64){
  if(!base64||!project)return;
  project.photo='data:image/jpeg;base64,'+base64;project.corners=[];setPhoto();
 }
 return {init,open,openConfigured,response,photo,addConfiguredSystem,saveWebDrawing,localSceneHistory,clearLocalSceneHistory,flushDraft,leave,resume(){setStep(studioStep,false);},arResult,openFeedback,leaveFeedback,startWorkshopPreview(data){
  const color=data.color||'#3e4b53';
  open({...data,color,preview3d:true,layoutRows:data.frames?.[0]?.rows||1,sceneSystems:importedFaces(data,color,'clear').map(item=>({...item,drawingFace:true}))});
 },startAccessory(kind,catalog,drawNow=false){
  open(drawNow?{configuredDrawing:true}:null);project.accessoryOnly=true;
  addLayer(kind,null,catalog);
  if(drawNow)setStep(2);
  refresh();
 }};
})();

