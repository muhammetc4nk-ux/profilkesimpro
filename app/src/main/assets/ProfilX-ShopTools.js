'use strict';

const ShopTools=(()=>{
 const tools=[
  ['recognize','Profil Tanıma'],['catalog','Katalog Sayfasını Bul'],
  ['drill','Delik ve Aksesuar Şablonu'],['glass','Cam İçin Karton Şablon'],
  ['passage','Doğrama Sökmeden Geçer mi?'],['archive','Renk ve Folyo Arşivi']
 ];
 const ns='http://www.w3.org/2000/svg';
 const fmt=new Intl.NumberFormat('tr-TR',{maximumFractionDigits:2});
 const mm=x=>fmt.format(x)+' mm';
 const el=(parent,tag,label)=>{const n=document.createElement(tag);if(label!=null)n.textContent=label;parent.append(n);return n;};
 const btn=(p,label,action)=>{const b=el(p,'button',label);b.type='button';b.onclick=action;return b;};
 function field(parent,label,value='',type='text'){
  const n=el(el(parent,'label',label),'input');
  n.type=type;
  if(type==='number'){n.step='any';n.inputMode='decimal';}
  if(type!=='file')n.value=value;
  return n;
 }
 let nativePhotoTarget;
 function imageField(parent,title){
  const input=field(parent,title,'','file');
  input.accept='image/*';
  if(window.ProfilX?.pickShopPhoto){
   input.hidden=true;
   btn(input.parentElement,'Fotoğraf seç',()=>{
    nativePhotoTarget=input;
    window.ProfilX.pickShopPhoto();
   });
  }
  return input;
 }
 window.loadProfilXShopPhoto=data=>{
  const input=nativePhotoTarget;
  nativePhotoTarget=null;
  if(!input?.isConnected||!data)return;
  const files=new DataTransfer();
  files.items.add(new File([Uint8Array.from(atob(data),c=>c.charCodeAt(0))],'ProfilX.jpg',{type:'image/jpeg'}));
  input.files=files.files;
  input.dispatchEvent(new Event('change'));
 };
 function numeric(input,min=0,max=10000){
  const n=input.valueAsNumber;
  if(!Number.isFinite(n)||n<min||n>max)throw Error('Ölçüyü kontrol edin: '+input.parentElement.firstChild.textContent);
  return n;
 }
 function svg(parent,width,height,box=[0,0,width,height],physical=false){
  const root=document.createElementNS(ns,'svg');
  root.setAttribute('viewBox',box.join(' '));
  if(physical){root.setAttribute('width',width+'mm');root.setAttribute('height',height+'mm');}
  parent.append(root);
  return (tag,attrs,value)=>{
   const n=document.createElementNS(ns,tag);
   for(const [key,v] of Object.entries(attrs))n.setAttribute(key,v);
   if(value!=null)n.textContent=value;
   root.append(n);
   return n;
  };
 }
 function polygon(draw,points,fill='none',stroke='#0f172a'){
  draw('polygon',{points:points.map(p=>p.join(',')).join(' '),fill,stroke,'vector-effect':'non-scaling-stroke'});
 }
 function line(draw,x1,y1,x2,y2,stroke='#334155',dash=''){
  draw('line',{x1,y1,x2,y2,stroke,'stroke-dasharray':dash,'vector-effect':'non-scaling-stroke'});
 }
 function form(panel,label,run){
  const fields=el(panel,'div');fields.className='project-tools-fields';
  let out;
  const refresh=()=>{
   out.replaceChildren();
   try{run(out);}catch(e){out.replaceChildren();el(out,'p',e.message);}
  };
  btn(panel,label,refresh);
  out=el(panel,'div');out.setAttribute('aria-live','polite');
  return {fields,refresh};
 }
 const normalized=s=>s.toLocaleUpperCase('tr-TR').replace(/[^0-9A-ZÇĞİÖŞÜ]/g,'');
 function openCatalog(link){
  if(window.ProfilX?.serviceManual)window.ProfilX.serviceManual(link);
  else window.open(link,'_blank','noopener,noreferrer');
 }
 function catalogResults(out,rows) {
  if(!rows.length){el(out,'p','Eşleşen katalog kaydı bulunamadı.');return;}
  for(const p of rows.slice(0,20)){
   const item=el(out,'article');item.className='shop-catalog-row';
   el(item,'strong',p.code+' · '+p.name);
   el(item,'p',p.brand+(p.width?' · '+mm(p.width)+' × '+mm(p.depth):'')+(p.page?' · Katalog sayfası '+p.page:''));
   if(p.image){const image=el(item,'img');image.src=p.image;image.alt=p.code+' katalog kesiti';}
   if(p.url)btn(item,p.pdfPage?'Katalogda sayfayı aç':'Kataloğu aç',()=>openCatalog(p.url+(p.pdfPage?'#page='+p.pdfPage:'')));
  }
 }
 function catalog(panel,profiles){
  const {fields,refresh}=form(panel,'Kodu veya adı ara',out=>{
   const q=normalized(query.value);
   if(!q)throw Error('Profil kodu, seri veya parça adı yazın.');
   const rows=profiles.filter(p=>normalized([p.code,p.brand,p.name].join(' ')).includes(q));
   rows.sort((a,b)=>Number(normalized(b.code)===q)-Number(normalized(a.code)===q));
   catalogResults(out,rows);
  });
  const query=field(fields,'Profil kodu, seri veya parça adı');
  query.onkeydown=e=>{if(e.key==='Enter')refresh();};
 }
 async function photoCanvas(file,max=950){
  if(!file||!file.type.startsWith('image/')||file.size>20*1024*1024)throw Error('20 MB altında bir fotoğraf seçin.');
  const bitmap=await createImageBitmap(file);
  const canvas=document.createElement('canvas'),scale=Math.min(1,max/Math.max(bitmap.width,bitmap.height));
  canvas.width=Math.max(1,Math.round(bitmap.width*scale));canvas.height=Math.max(1,Math.round(bitmap.height*scale));
  canvas.getContext('2d').drawImage(bitmap,0,0,canvas.width,canvas.height);
  bitmap.close();
  return canvas;
 }
 function recognize(panel,profiles){
  const {fields,refresh}=form(panel,'Benzer kesitleri göster',out=>{
   const w=numeric(width,1,500),h=numeric(depth,1,500);
   const rows=profiles.filter(p=>p.width&&p.depth).map(p=>({...p,score:Math.min(
    Math.hypot(w-p.width,h-p.depth),Math.hypot(h-p.width,w-p.depth))})).sort((a,b)=>a.score-b.score).slice(0,8);
   catalogResults(out,rows.map(p=>({...p,name:p.name+' · ölçü farkı '+mm(p.score)})));
  });
  const photo=imageField(fields,'Kesit fotoğrafı');
  const ruler=field(fields,'Fotoğraftaki cetvel aralığı (mm)',50,'number');
  const width=field(fields,'Kesit eni (mm)','','number'),depth=field(fields,'Kesit derinliği (mm)','','number');
  const guide=el(fields,'p','Ölçüleri elle gir veya fotoğrafta cetvel aralığının iki ucunu, ardından kesiti çevreleyen kutunun karşılıklı iki köşesini işaretle.');
  const preview=el(panel,'div');preview.className='shop-photo';
  let version=0;
  photo.onchange=async()=>{
   const request=++version;preview.replaceChildren();
   if(!photo.files.length)return;
   try{
    const canvas=await photoCanvas(photo.files[0]);
    if(request!==version)return;
    const source=canvas.cloneNode(),ctx=canvas.getContext('2d');
    source.getContext('2d').drawImage(canvas,0,0);
    preview.append(canvas);
    const points=[];
    btn(preview,'Fotoğraf işaretlerini sıfırla',()=>{points.length=0;ctx.drawImage(source,0,0);});
    canvas.onclick=e=>{
     if(points.length===4)return;
     const box=canvas.getBoundingClientRect(),x=(e.clientX-box.left)*canvas.width/box.width,y=(e.clientY-box.top)*canvas.height/box.height;
     points.push([x,y]);ctx.fillStyle='#ffcd39';ctx.beginPath();ctx.arc(x,y,5,0,Math.PI*2);ctx.fill();
     if(points.length!==4)return;
     const [a,b,c,d]=points,r=Math.hypot(a[0]-b[0],a[1]-b[1]);
     try{
      if(r<3)throw Error('Cetvelin iki ucunu daha uzaktan işaretleyin.');
      const k=numeric(ruler,1,500)/r;
      width.value=(Math.abs(d[0]-c[0])*k).toFixed(2);depth.value=(Math.abs(d[1]-c[1])*k).toFixed(2);
      refresh();
     }catch(error){guide.textContent=error.message;}
    };
   }catch(error){if(request===version)el(preview,'p',error.message);}
  };
 }
 const pageWidth=190,pageHeight=277,stepX=180,stepY=267;
 function createTiles(width,height,paint){
  const columns=Math.max(1,Math.ceil((width-10)/stepX)),rows=Math.max(1,Math.ceil((height-10)/stepY));
  if(columns*rows>150)throw Error('Şablon 150 A4 sayfasını aşıyor. Parçayı bölerek yazdırın.');
  return {columns,rows,paint};
 }
 function printTiles({columns,rows,paint}){
  const print=document.getElementById('shopPrint');
  print.replaceChildren();
  for(let row=0;row<rows;row++)for(let col=0;col<columns;col++){
   const page=el(print,'section');page.className='shop-print-page';
   el(page,'p','ProfilX · '+(row+1)+'/'+rows+' sıra · '+(col+1)+'/'+columns+' sütun · %100');
   const x=col*stepX,y=row*stepY;
   const draw=svg(page,pageWidth,pageHeight,[x,y,pageWidth,pageHeight],true);
   paint(draw);
   draw('rect',{x:x+.1,y:y+.1,width:pageWidth-.2,height:pageHeight-.2,fill:'none',stroke:'#576374','stroke-width':.15});
   if(col<columns-1)line(draw,x+stepX,y,x+stepX,y+pageHeight,'#64748b','1 1');
   if(row<rows-1)line(draw,x,y+stepY,x+pageWidth,y+stepY,'#64748b','1 1');
   line(draw,x+8,y+pageHeight-5,x+58,y+pageHeight-5,'#dc2626');
   draw('text',{x:x+8,y:y+pageHeight-7,'font-size':3,fill:'#dc2626'},'Kontrol: 50 mm');
  }
  document.body.classList.add('shop-print');
  if(window.ProfilX)window.ProfilX.print('ProfilX 1-1 Şablon');
  else window.print();
 }
 function previewTemplate(out,width,height,paint){
  const tiles=createTiles(width,height,paint);
  const sample=el(out,'div');sample.className='shop-template-preview';
  paint(svg(sample,width,height));
  el(out,'p',tiles.columns*tiles.rows+' A4 sayfa · 10 mm bindirme. Yazdırırken %100 / gerçek boyut seçin ve kırmızı çizginin 50 mm geldiğini ölçün.');
  btn(out,'1:1 şablonu yazdır / PDF',()=>printTiles(tiles));
 }
 function drill(panel){
  const {fields,refresh}=form(panel,'Delik şablonunu oluştur',out=>{
   const w=numeric(length,1,6000),h=numeric(face,1,500);
   const holes=points.value.trim().split(/\n+/).map(row=>row.trim().split(/[ ;]+/).map(x=>Number(x.replace(',','.'))));
   if(!holes.length||holes.length>80||holes.some(row=>row.length!==3||!row.every(Number.isFinite)))throw Error('Her satıra uçtan mesafe, yan kenardan mesafe ve çap girin. Örnek: 35 20 6');
   const origin=from.value==='Sağ uç';
   const positions=holes.map(([x,y,diameter])=>[origin?w-x:x,y,diameter/2]);
   if(positions.some(([x,y,r])=>r<=0||x-r<0||x+r>w||y-r<0||y+r>h))throw Error('Bir delik profil sınırının dışında kalıyor.');
   previewTemplate(out,w+8,h+8,draw=>{
    polygon(draw,[[4,4],[w+4,4],[w+4,h+4],[4,h+4]]);
    for(const [x0,y0,r] of positions){
     const x=x0+4,y=y0+4;
     draw('circle',{cx:x,cy:y,r,fill:'none',stroke:'#0f172a','stroke-width':.25});
     line(draw,x-r,y,x+r,y);line(draw,x,y-r,x,y+r);
    }
   });
  });
  const length=field(fields,'Profil boyu (mm)',200,'number'),face=field(fields,'Profil yüzü (mm)',40,'number');
  const from=el(el(fields,'label','Ölçü başlangıcı'),'select');
  for(const side of ['Sol uç','Sağ uç'])el(from,'option',side);
  const points=el(el(fields,'label','Delikler · uçtan, yandan, çap (mm). Her satıra bir delik'),'textarea');
  points.value='35 20 6\n85 20 6';
 }
 function glass(panel){
  const {fields,refresh}=form(panel,'Cam konturunu oluştur',out=>{
   const [a,b,c,d,g]=measures.map(input=>numeric(input,1,6000));
   const position=(left,right,sign)=>{
    const x=(left*left+g*g-right*right)/(2*g),q=left*left-x*x;
    if(q<=0)throw Error('Kenarlar ve çapraz aynı dörtgeni oluşturmuyor.');
    return [x,sign*Math.sqrt(q)];
   };
   const points=[[0,0],position(a,b,-1),[g,0],position(d,c,1)];
   const turns=points.map((p,i)=>{
    const q=points[(i+1)%4],r=points[(i+2)%4];
    return (q[0]-p[0])*(r[1]-q[1])-(q[1]-p[1])*(r[0]-q[0]);
   });
   if(!turns.every(n=>n>0))throw Error('Köşeleri sırayla ölçün. Dörtgen dışbükey olmalı.');
   const angle=Math.atan2(points[1][1],points[1][0]),cos=Math.cos(angle),sin=Math.sin(angle);
   const rotated=points.map(([x,y])=>[x*cos+y*sin,-x*sin+y*cos]);
   const xs=rotated.map(p=>p[0]),ys=rotated.map(p=>p[1]);
   const xmin=Math.min(...xs),ymin=Math.min(...ys);
   const marks=rotated.map(([x,y])=>[x-xmin+4,y-ymin+4]);
   const upper=numeric(cutTop,0,a-.01),right=numeric(cutRight,0,b-.01);
   if(Boolean(upper)!==Boolean(right))throw Error('Köşe kırpması için iki kenardaki mesafeyi de girin.');
   const toward=(start,end,ratio)=>start.map((value,i)=>value+(end[i]-value)*ratio);
   const shape=upper?[marks[0],toward(marks[1],marks[0],upper/a),toward(marks[1],marks[2],right/b),marks[2],marks[3]]:marks;
   el(out,'p','Karşı çapraz (2–4): '+mm(Math.hypot(points[1][0]-points[3][0],points[1][1]-points[3][1])));
   previewTemplate(out,Math.max(...xs)-xmin+8,Math.max(...ys)-ymin+8,draw=>{
    polygon(draw,shape);
    marks.forEach(([x,y],i)=>draw('text',{x:x+2,y:y+5,'font-size':4,fill:'#071a2b'},i+1));
   });
  });
  el(fields,'p','Sol üstten başlayarak saat yönünde ölçün. Son cam ölçülerini kullanın.');
  const measures=['Üst kenar 1–2','Sağ kenar 2–3','Alt kenar 3–4','Sol kenar 4–1','Çapraz 1–3'].map((name,i)=>field(fields,name+' (mm)',[600,500,600,500,781.02497][i],'number'));
  const cutTop=field(fields,'Sağ üst kırpma · üst kenardan (mm)',0,'number');
  const cutRight=field(fields,'Sağ üst kırpma · sağ kenardan (mm)',0,'number');
 }
 function passage(panel){
  const {fields,refresh}=form(panel,'Üstten geçişi göster',out=>{
   const w=numeric(length,1,6000),d=numeric(thickness,1,3000),v=numeric(vertical,1,6000),h=numeric(horizontal,1,6000);
   const left=-Math.max(w,d,v)*1.4, top=-h, right=v, bottom=Math.max(w,d,h)*1.4;
   const draw=svg(out,right-left,bottom-top,[left,top,right-left,bottom-top]);
   const room=[[left,-h],[v,-h],[v,bottom],[0,bottom],[0,0],[left,0]];
   polygon(draw,room,'#163a51','#70cbd3');
   const x=Number(moveX.value)*v/100,y=Number(moveY.value)*h/100;
   const theta=Number(angle.value)*Math.PI/180,cos=Math.cos(theta),sin=Math.sin(theta);
   const frame=[[-w/2,-d/2],[w/2,-d/2],[w/2,d/2],[-w/2,d/2]].map(([u,t])=>[x+u*cos-t*sin,y+u*sin+t*cos]);
   const inside=([a,b])=>a>=left&&a<=v&&b>=-h&&b<=bottom&&(a>=0||b<=0);
   const crossesInnerCorner=frame.some((a,i)=>{
    const b=frame[(i+1)%4];
    if((a[0]<0)===(b[0]<0))return false;
    return a[1]-(b[1]-a[1])*a[0]/(b[0]-a[0])>0;
   });
   const collision=frame.some(p=>!inside(p))||crossesInnerCorner;
   polygon(draw,frame,collision?'#ff8069':'#63e0ae','#edfaff');
   el(out,'p',(collision?'Bu konumda duvarla çakışıyor.':'Bu konumda çakışma görünmüyor.')+' Dönüş: '+angle.value+'° · X '+mm(x)+' · Y '+mm(y));
   el(out,'p','Düzlemdeki hareketi sürgülerle dene. Kapı yüksekliğini, kaldırma ve eğme payını sahada kontrol et.');
  });
  const length=field(fields,'Taşınan kasanın yatay boyu (mm)',1500,'number');
  const thickness=field(fields,'Kasayla birlikte taşınan derinlik (mm)',100,'number');
  const horizontal=field(fields,'Giriş koridoru net genişliği (mm)',900,'number');
  const vertical=field(fields,'Dönüş koridoru en dar net genişliği (mm)',850,'number');
  const range=(title,min,max,value)=>{
   const n=field(fields,title,value,'range');
   Object.assign(n,{min,max,value});n.oninput=refresh;return n;
  };
  const moveX=range('Yatay konum',-210,150,30),moveY=range('Dikey konum',-160,210,-40),angle=range('Kasa dönüş açısı',0,180,0);
  refresh();
 }
 function archive(panel,getContext){
  const key='profilx-finish-archive-v1';
  const fields=el(panel,'div');fields.className='project-tools-fields';
  const job=field(fields,'İş / daire',getContext()?.title||'');
  const code=field(fields,'RAL / folyo / sipariş kodu'),supplier=field(fields,'Tedarikçi');
  const note=field(fields,'Profil, seri veya açıklama'),photo=imageField(fields,'Etiket fotoğrafı');
  let records=[];
  try{records=JSON.parse(localStorage.getItem(key))||[];}catch(e){}
  const status=el(panel,'p');status.setAttribute('role','status');
  const add=btn(panel,'Renk kaydını ekle',async()=>{
   if(!job.value.trim()||!code.value.trim()){status.textContent='İş adını ve renk/folyo kodunu girin.';return;}
   add.disabled=true;
   try{
    const entry={job:job.value.trim(),code:code.value.trim(),supplier:supplier.value.trim(),note:note.value.trim(),date:new Date().toISOString()};
    if(photo.files.length)entry.image=(await photoCanvas(photo.files[0],550)).toDataURL('image/jpeg',.72);
    const previous=JSON.parse(localStorage.getItem(key))||[];
    const next=[entry,...previous];
    localStorage.setItem(key,JSON.stringify(next));records=next;
    code.value='';note.value='';photo.value='';status.textContent='Renk kaydı eklendi.';render();
   }catch(e){status.textContent='Kayıt eklenemedi. '+e.message;}
   finally{add.disabled=false;}
  });
  const search=field(panel,'Arşivde iş, kod veya tedarikçi ara');
  const list=el(panel,'div');
  function render(){
   list.replaceChildren();
   const q=normalized(search.value);
   for(const item of records.filter(r=>normalized([r.job,r.code,r.supplier,r.note].join(' ')).includes(q))){
    const row=el(list,'article');row.className='shop-catalog-row';
    el(row,'strong',item.job+' · '+item.code);
    el(row,'p',[item.supplier,item.note,new Date(item.date).toLocaleDateString('tr-TR')].filter(Boolean).join(' · '));
    if(item.image){const image=el(row,'img');image.src=item.image;image.alt='Renk etiketi';image.loading='lazy';}
   }
   if(!list.childElementCount)el(list,'p','Eşleşen renk kaydı yok.');
  }
  search.oninput=render;render();
 }
 function mount(root,getContext,getProfiles){
  const menu=el(root,'div');menu.className='project-tools-actions';
  const panel=el(root,'section'),actions={recognize,catalog,drill,glass,passage,archive};
  let current='';
  for(const [id,title] of tools)btn(menu,title,()=>{
   panel.replaceChildren();
   if(current===id){current='';return;}
   current=id;
   el(panel,'h3',title);
   actions[id](panel,id==='archive'?getContext:getProfiles());
  });
 }
 const temaCatalog='https://temaaluminyum.com.tr/wp-content/uploads/2016/10/isi-yalitimsiz-kapi-pencere-sistemi-katalogu.pdf';
 const tema=[
  ["3101", "Standart kutu", 49.0, 60.0, 79],
  ["3102", "Geniş kutu", 90.0, 60.0, 79],
  ["3103", "İnce çift kanallı", 20.7, 60.0, 79],
  ["3104", "Geniş tek kanallı", 110.0, 60.0, 79],
  ["3106", "Açılı / kavisli köşe profili", 65.0, 65.0, 80],
  ["3105", "Standart kanat", 66.0, 60.0, 80],
  ["3107", "Kanat adaptörü", 22.0, 55.9, 80],
  ["3010", "Etek profili", 102.9, 45.4, 74],
  ["3011", "45° köşe profili", 65.6, 65.5, 75],
  ["3109", "Etek profili", 133.0, 60.0, 81],
  ["3112", "Cam çıtası · eğimli", 22.0, 16.5, 82],
  ["3111", "Cam çıtası · düz", 17.0, 23.5, 82],
  ["3001", "Dar kasa", 25.0, 45.5, 71],
  ["3004", "Geniş kasa", 42.0, 45.4, 71],
  ["3007", "Ekstra geniş kasa", 74.0, 45.5, 71],
  ["3003", "Standart kayıt", 25.0, 45.5, 73],
  ["3006", "Geniş kayıt", 43.0, 45.4, 73],
  ["3009", "Ekstra geniş kayıt", 76.0, 45.5, 73],
  ["3002", "Standart kanat", 42.0, 45.5, 72],
  ["3005", "Geniş kanat", 59.5, 45.4, 72],
  ["3008", "Ekstra geniş kanat", 93.0, 45.4, 72],
  ["3020", "Cam çıtası · geniş", 17.0, 29.1, 74],
  ["3021", "Cam çıtası · dar", 17.0, 14.0, 74],
 ].map(([code,name,width,depth,page])=>({code:'T.'+code,name,width,depth,page,pdfPage:page,
  brand:Number(code)<3100?'Tema ALDOKS':'Tema C60',url:temaCatalog}));
 return {mount,tema};
})();
