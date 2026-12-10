'use strict';

const ShopTools=(()=>{
 const tools=[
  ['recognize','Profil Tanıma'],['catalog','Katalog Sayfasını Bul'],
  ['measure','Ölçü Al']
 ];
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
 function mount(root,getProfiles){
  const menu=el(root,'div');menu.className='project-tools-actions';
  const panel=el(root,'section'),actions={recognize,catalog};
  let current='';
  function select(id,title){
   if(current===id)return;
   panel.replaceChildren();
   panel.classList.remove('measure-tool');
   current=id;
   el(panel,'h3',title);
   panel.classList.toggle('measure-tool',id==='measure');
   if(id==='measure')MeasureTools.mount(panel);
   else actions[id](panel,getProfiles());
  }
  for(const [id,title] of tools)btn(menu,title,()=>{
   if(current===id){
    current='';
    panel.replaceChildren();
    panel.classList.remove('measure-tool');
   }else select(id,title);
  });
  return {measure:()=>select('measure','Ölçü Al')};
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
