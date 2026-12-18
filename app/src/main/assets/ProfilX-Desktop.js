'use strict';

const ProfilXDesktop=(()=>{
 const $=id=>document.getElementById(id);
 const fmt=new Intl.NumberFormat('tr-TR',{maximumFractionDigits:3});
 const format=value=>typeof value==='number'?fmt.format(value):String(value??'');
 const catalog=ProfilXDesktopCatalog;
 let root, actions;
 const positions=[];
 const el=(parent,tag,value)=>{
  const node=document.createElement(tag);
  if(value!=null)node.textContent=value;
  parent.append(node);
  return node;
 };
 function button(parent,label,run){
  const control=el(parent,'button',label);
  control.type='button';
  control.onclick=run;
  return control;
 }
 function field(parent,label,value='',type='number'){
  const control=el(el(parent,'label',label),'input');
  control.type=type;
  if(type==='number')control.step='any';
  if(type!=='file')control.value=value;
  return control;
 }
 function select(parent,label,choices){
  const control=el(el(parent,'label',label),'select');
  choices.forEach((choice,i)=>{el(control,'option',choice).value=String(i);});
  return control;
 }
 function box(parent){
  const child=el(parent,'div');child.className='grid';
  return child;
 }
 function number(value,min,max,label,integer=false){
  const n=Number(String(value??'').trim().replace(',','.'));
  if(!String(value??'').trim()||!Number.isFinite(n)||n<min||n>max||(integer&&!Number.isInteger(n)))
   throw Error(label+' için '+format(min)+'–'+format(max)+' aralığında geçerli bir değer girin.');
  return n;
 }
 function status(parent){
  const note=el(parent,'p');note.className='status';note.setAttribute('role','status');return note;
 }
 function table(parent,headers,rows){
  const wrapper=el(parent,'div');wrapper.style.overflowX='auto';
  const t=el(wrapper,'table'), header=el(el(t,'thead'),'tr'), body=el(t,'tbody');
  headers.forEach(item=>el(header,'th',item));
  for(const row of rows){
   const line=el(body,'tr');
   row.forEach(item=>el(line,'td',format(item)));
  }
 }
 function show(title,render){
  actions.openRoute(title);
  root.replaceChildren();
  render(root);
 }
 function report(title,fill){
  const print=$('desktopReport');
  print.replaceChildren();
  el(print,'h1',title);
  fill(print);
  document.body.classList.add('desktop-print');
  print.hidden=false;
  window.print();
 }
 function generalGuide(article,filter=''){
  const folderLabels={DRAWING:'Çizimden İmalata',PHOTO:'Fotoğraftan okuma ve PDF',TOOLS:'Hesap ve atölye araçları',ACCOUNT:'Hesap, geçmiş ve ayarlar'};
  const normalize=s=>s.toLocaleLowerCase('tr-TR').normalize('NFD').replace(/\p{M}/gu,'').replace(/ı/g,'i');
  const words=normalize(filter).split(/\s+/).filter(word=>word.length>2||word==='m²');
  let found=0;
  for(const [folder,label] of Object.entries(folderLabels)){
   const topics=catalog.guide.filter(([category,title,keys])=>category===folder&&(!words.length||words.some(word=>normalize(title+' '+keys).includes(word))));
   if(!topics.length)continue;
   found+=topics.length;
   el(article,'h3',label);
   for(const [,title,,answer] of topics){
    const group=el(article,'details');group.open=Boolean(words.length);
    el(group,'summary',title);
    const paragraph=el(group,'p',answer);paragraph.style.whiteSpace='pre-line';
   }
  }
  if(!found)el(article,'p','Aramana uygun kılavuz maddesi bulunamadı.');
 }
 function guide(){
  show('Uygulama kullanım kılavuzu',parent=>{
   const search=field(parent,'Uygulama hakkında soru sor','','search'), article=el(parent,'div');
   const update=()=>{article.replaceChildren();generalGuide(article,search.value);};
   search.addEventListener('input',update);update();
  });
 }
 function motorGuides(privateCatalog=null){
  show(privateCatalog?'Albert Genau motor kumanda ayarları':'Motor kumanda tanıtımları',parent=>{
   el(parent,'p','Motor modelini ve üreticinin kılavuzunu doğrulayın. Hareket alanını boş tutun.');
   for(const [brand,topics] of Object.entries(privateCatalog?.motors||catalog.motors)){
    const group=el(parent,'details');el(group,'summary',brand);
    for(const [title,steps] of topics){
     const item=el(group,'details');el(item,'summary',title);
     const list=el(item,'ol');
     steps.map(step=>step.replace(/^\d+[.]\s*/,'').trim()).filter(Boolean).forEach(step=>el(list,'li',step));
    }
   }
  });
 }
 function glass(saved=[]){
  show('Cam m² hesaplama',parent=>{
   const rows=el(parent,'div'),out=status(parent); let fields=[];
   const add=(w='',h='',quantity=1)=>{
    const item=box(rows);
    const row=[field(item,'En (mm)',w),field(item,'Yükseklik (mm)',h),field(item,'Cam adedi',quantity)];
    fields.push(row);
    for(const input of row)input.addEventListener('input',()=>out.textContent='');
    button(item,'Kaldır',()=>{item.remove();fields=fields.filter(entry=>entry!==row);out.textContent='';});
   };
   if(saved.length)saved.forEach(row=>add(...row));
   else add();
   button(parent,'Cam ekle',()=>add());
   button(parent,'Toplam m² hesapla',()=>{
    try{
     if(!fields.length)throw Error('Önce cam ekleyin.');
     const values=fields.map(([w,h,q])=>number(w.value,.1,100000,'En')*number(h.value,.1,100000,'Yükseklik')*number(q.value,1,1000,'Adet',true)/1e6);
     out.textContent=values.map((area,i)=>'Cam '+(i+1)+' · '+fmt.format(area)+' m²').join(' / ')+' · Toplam '+fmt.format(values.reduce((sum,area)=>sum+area,0))+' m²';
    }catch(error){out.textContent=error.message;}
   });
  });
 }
 const catalogSections={
  AT64F07:['Kasa Profili','RWT64'],AT116F03:['Kasa Profili','RST116'],
  AT116F16:['Tek raylı kasa profili','RST116'],AT116V02:['Kanat Profili','RST116'],
  T116A06:['Adaptör Profili','RST116'],T116A09:['Kenet profili','RST116'],
  '25G12':['Cam Çıtası','RST116 / RWT64'],'25G37':['Cam Çıtası','RST116 / RWT64'],'25G14':['Cam Çıtası','RST116 / RWT64']
 };
 const catalogKey=value=>String(value||'').toLocaleUpperCase('tr').normalize('NFD').replace(/\p{M}/gu,'').replace(/[^A-Z0-9]/g,'');
 function catalogEntry(row){
  let code=catalogKey(row.code),maker=catalogKey(row.manufacturer),system=catalogKey(row.system);
  if(code.startsWith('ASAS')){code=code.slice(4);maker='ASAS';}
  if(maker&&!['ASAS','RESCARA','ASASRESCARA'].includes(maker))return null;
  if(/^T(?:64|116)[FV]\d{2}$/.test(code))code='A'+code;
  if(/^256(?:12|14|37)$/.test(code)&&(maker==='ASAS'||/RST116|RWT64/.test(system))&&catalogKey(row.name).includes('CAMCIT'))code='25G'+code.slice(3);
  if(!Object.hasOwn(catalogSections,code))return null;
  return {code,name:catalogSections[code][0],system:catalogSections[code][1],icon:'profile_section_'+code.toLowerCase()+'.webp'};
 }
 function reconcileCatalogReports(reports){
  reports.sort((a,b)=>(a.document?.page||0)-(b.document?.page||0));
  for(const data of reports){
   const d=data.document||{};
   const prior=reports.filter(r=>r!==data&&d.format==='logikal'&&r.document?.format==='logikal'&&d.reference&&r.document.reference===d.reference&&d.pages&&r.document.pages===d.pages&&r.document.page===d.page-1);
   for(const row of data.rows||[]){
    if(row.continuation&&!row.code&&!row.name&&prior.length===1){
     const previous=prior[0].rows?.at(-1);
     if(previous?.code){for(const k of ['code','name','manufacturer','system'])row[k]=previous[k]||'';}
    }
    row.logikal=d.format==='logikal';
    const entry=catalogEntry(row);
    if(entry){row.icon=entry.icon;row.catalogCode=entry.code;row.name=row.name||entry.name;row.system=entry.system;}
   }
  }
 }
 function packing(rows,stocks,kerf){
  const groups=new Map();
  for(const row of rows){const key=row.catalogCode?'ASAŞ:'+row.catalogCode:row.code;if(!groups.has(key))groups.set(key,[]);groups.get(key).push(row);}
  return [...groups.values()].flatMap(group=>{
   const candidates=stocks.map(stock=>({stock,...Workshop.pack(group,stock,kerf)[0]}))
    .filter(item=>!item.tooLong.length)
    .sort((a,b)=>a.stock*a.bars.length-b.stock*b.bars.length||a.bars.length-b.bars.length);
   if(!candidates.length)throw Error(group[0].code+' ölçüsü stok boyuna sığmıyor.');
   return candidates[0].bars.map((bar,i)=>({stock:candidates[0].stock,code:group[0].code,name:group.find(row=>row.name)?.name||"",icon:group.find(row=>row.icon)?.icon||"",index:i+1,
    leftover:bar.left/100,lengths:bar.pieces.map(part=>part.l),parts:bar.pieces,kerf}));
  });
 }
 function cutProgress(plan){
  const groups=new Map(),rows=new Map();let total=0;
  for(const bar of plan){
   const grouped=new Map();
   for(const part of bar.parts){
    const key=JSON.stringify([bar.code,part.position||'',part.l,part.left??'',part.right??'']);
    if(!grouped.has(key))grouped.set(key,{key,part,total:0,done:0});
    grouped.get(key).total++;total++;
   }
   const list=[...grouped.values()];rows.set(bar,list);
   for(const row of list){if(!groups.has(row.key))groups.set(row.key,[]);groups.get(row.key).push(row);}
  }
  return {rows,groups,total,get done(){return [...rows.values()].flat().reduce((n,r)=>n+r.done,0);}};
 }
 function bars(parent,plan,tracking=null,interactive=false){
  const net=plan.reduce((sum,b)=>sum+b.lengths.reduce((n,l)=>n+l,0),0);
  const saw=plan.reduce((sum,b)=>sum+b.kerf*b.lengths.length,0);
  const waste=plan.reduce((sum,b)=>sum+b.leftover,0);
  el(parent,'p',plan.length+' stok boyu · '+plan.reduce((n,b)=>n+b.lengths.length,0)+' parça · Kesim '+format(net)+' mm · Fire '+format(waste)+' mm · Testere '+format(saw)+' mm');
  const legend=el(parent,'p');legend.textContent='Yeşil: kesilecek parça · Kırmızı: kalan fire · Sarı: testere payı';
  const updates=[];
  const refresh=()=>updates.forEach(fn=>fn());
  if(tracking){
   const overall=el(parent,'h3');
   updates.push(()=>overall.textContent=(tracking.done===tracking.total?'Kesim tamamlandı':'Kesim takibi')+' · '+tracking.done+'/'+tracking.total+' adet · Kalan '+(tracking.total-tracking.done));
  }
  for(const bar of plan){
   const card=el(parent,'section');card.className='studio-stock-card';
   el(card,'h3',[bar.name,bar.code].filter((v,i,a)=>v&&a.indexOf(v)===i).join(' · ')+' · Çubuk '+bar.index+' · '+format(bar.stock)+' mm');
   if(bar.icon){const preview=el(card,'img');preview.src=bar.icon;preview.alt='Profil kesiti';preview.style.cssText='display:block;max-width:100%;height:110px;object-fit:contain; background:white';}
   const line=el(card,'div');line.className='studio-bar-track';
   line.setAttribute('aria-label',bar.code+' '+bar.index+'. çubuk');
   const add=(kind,length)=>{
    if(length>0){const block=el(line,'span');block.className='studio-'+kind;block.style.flexBasis=(100*length/bar.stock)+'%';block.title=format(length)+' mm';}
   };
   for(const length of bar.lengths){add('cut',length);add('kerf',bar.kerf);}
   add('rest',bar.leftover);
   el(card,'p','Kalan '+format(bar.leftover)+' mm · Testere '+format(bar.kerf*bar.lengths.length)+' mm');
   table(card,['Sıra','Poz','Kesim (mm)','Sol açı','Sağ açı'],bar.parts.map((part,i)=>[
    i+1,part.position||'—',part.l,part.left===''||part.left==null?'—':format(part.left)+'°',part.right===''||part.right==null?'—':format(part.right)+'°']));
   if(tracking){
    el(card,'h4','Kesim takibi');
    for(const row of tracking.rows.get(bar)){
     const line=el(card,'div');const part=row.part;
     el(line,'strong',format(part.l)+' mm · '+(part.position||'Poz belirtilmedi')+' · '+(part.left??'—')+'° / '+(part.right??'—')+'°');
     const message=el(line,'p');
     let minus,plus,all;
     if(interactive){
      minus=button(line,'−1',()=>{row.done=Math.max(0,row.done-1);refresh()});
      plus=button(line,'+1 kesildi',()=>{row.done=Math.min(row.total,row.done+1);refresh()});
      all=button(line,'Tümü',()=>{row.done=row.done===row.total?0:row.total;refresh()});
     }
     updates.push(()=>{
      const group=tracking.groups.get(row.key),done=group.reduce((n,r)=>n+r.done,0),total=group.reduce((n,r)=>n+r.total,0);
      message.textContent=(done===total?'Kesildi':done===0?'Bekliyor':'Kısmen kesildi')+' · '+done+'/'+total+' adet · Kalan '+(total-done)+' · Bu çubuk: '+row.done+'/'+row.total;
      if(interactive){minus.disabled=row.done===0;plus.disabled=row.done===row.total;all.textContent=row.done===row.total?'Geri al':'Tümü';}
     });
    }
   }
  }
  refresh();
 }
 async function scanPhoto(file,mode='cut'){
  const bitmap=await createImageBitmap(file);
  const canvas=document.createElement('canvas'),scale=Math.min(1,2800/Math.max(bitmap.width,bitmap.height));
  canvas.width=Math.max(1,Math.round(bitmap.width*scale));canvas.height=Math.max(1,Math.round(bitmap.height*scale));
  try{
   const ctx=canvas.getContext('2d');ctx.fillStyle='white';ctx.fillRect(0,0,canvas.width,canvas.height);
   ctx.drawImage(bitmap,0,0,canvas.width,canvas.height);
  }finally{bitmap.close();}
  const photo=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.8));
  if(!photo)throw Error('Fotoğraf açılamadı.');
  const response=await fetch('/api/cut-vision',{method:'POST',headers:{'Content-Type':'image/jpeg',
   'X-ProfilX-Cut-Vision-Provider':'gemini','X-ProfilX-Vision-Mode':mode},body:photo});
  if(!response.ok)throw Error(response.status===429?'Fotoğraf tarama kotası doldu.':'Fotoğraf taraması tamamlanamadı.');
  const data=await response.json();
  if(mode==='auto') for(const row of data.rows||[]){
   const b=row.section_box;
   if(!Array.isArray(b)||b.length!==4||!b.every(Number.isInteger))continue;
   const [t,l,d,r]=b;
   if(t<0||l<0||d>1000||r>1000||d-t<8||r-l<8||(d-t)*(r-l)>160000)continue;
   const x=Math.floor(Math.max(0,l-(r-l)/12)*canvas.width/1000),y=Math.floor(Math.max(0,t-(d-t)/12)*canvas.height/1000);
   const w=Math.ceil(Math.min(1000,r+(r-l)/12)*canvas.width/1000)-x,h=Math.ceil(Math.min(1000,d+(d-t)/12)*canvas.height/1000)-y;
   const crop=document.createElement('canvas'),scale=Math.min(1,720/Math.max(w,h));crop.width=Math.max(1,Math.round(w*scale));crop.height=Math.max(1,Math.round(h*scale));
   crop.getContext('2d').drawImage(canvas,x,y,w,h,0,0,crop.width,crop.height);row.icon=crop.toDataURL('image/jpeg',.9);
  }
  return data;
 }
 function pieceInventory(){
  show('Elimizdeki Parça Malzemeler',parent=>{
   el(parent,'p','Renkli hazır profil parçaları, ham boyama stoklarından ayrı tutulur. Kayıtlar bu tarayıcıda hesabınıza özel saklanır.');
   const panel=el(parent,'section'),notice=status(panel);
   notice.textContent='Malzeme kayıtları yükleniyor…';
   const normalize=v=>String(v).trim().toLocaleLowerCase('tr-TR');
   const validate=(profile,color,length,quantity)=>{
    profile=String(profile).trim();color=String(color).trim();
    if(!profile||!color)throw Error('Profil adı ve renk boş bırakılamaz.');
    if(profile.length>100||color.length>100)throw Error('Profil adı ve renk en fazla 100 karakter olabilir.');
    const raw=String(length).trim().replace(',','.');
    if(!/^[0-9]+(?:\.[0-9]{1,2})?$/.test(raw))throw Error('Parça boyunu mm olarak girin.');
    const len=number(raw,.1,100000,'Parça boyu');
    if(Math.abs(len*10-Math.round(len*10))>1e-6)throw Error('Parça boyu 0,1 mm hassasiyetinde olmalı.');
    if(!/^[0-9]+$/.test(String(quantity).trim()))throw Error('Adet pozitif tam sayı olmalı.');
    return {profile,color,length:Math.round(len*10)/10,quantity:number(quantity,1,2147483647,'Adet',true)};
   };
   (async()=>{
    try{
     const response=await fetch('/api/project-share',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:'identity'})});
     if(!response.ok)throw Error('Hesabınız doğrulanamadı.');
     const {owner}=await response.json();
     if(typeof owner!=='string'||!owner)throw Error('Hesabınız doğrulanamadı.');
     const key='optiprofil.colored-pieces.v1.'+owner;
     const saved=JSON.parse(localStorage.getItem(key)||'[]');
     if(!Array.isArray(saved))throw Error('Mevcut kayıtlar okunamadı.');
     let items=saved.map(row=>validate(row.profile,row.color,row.length,row.quantity));
     if(panel.parentElement!==parent)return;
     notice.textContent='';
     const form=el(panel,'section'),search=field(panel,'Profil adı veya renk ile ara','','text'),summary=el(panel,'p'),list=el(panel,'div');
     function persist(next){localStorage.setItem(key,JSON.stringify(next));items=next;}
     function render(){
      list.replaceChildren();
      const shown=items.map((item,index)=>({item,index})).filter(({item})=>normalize(item.profile+' '+item.color).includes(normalize(search.value)));
      summary.textContent=shown.length+' stok kaydı · '+format(shown.reduce((sum,{item})=>sum+item.quantity,0))+' adet parça';
      if(!shown.length){el(list,'p',items.length?'Aramanıza uyan parça bulunamadı.':'Henüz parça malzeme eklenmedi.');return;}
      for(const {item,index} of shown){
       const card=el(list,'section');card.className='studio-stock-card';
       el(card,'h3',item.profile);el(card,'p','Renk: '+item.color+' · '+format(item.length)+' mm × '+format(item.quantity)+' adet');
       button(card,'Düzenle',()=>edit(index));
       button(card,'Sil',()=>{
        if(!window.confirm(item.profile+' · '+item.color+' · '+format(item.length)+' mm × '+item.quantity+' adet silinsin mi?'))return;
        try{persist(items.filter((_,i)=>i!==index));edit();render();notice.textContent='Kayıt silindi.';}
        catch(error){notice.textContent='Kayıt silinemedi: '+error.message;}
       });
      }
     }
     function edit(index=-1){
      form.replaceChildren();
      const old=items[index];
      el(form,'h3',old?'Parça malzemeyi düzenle':'Yeni parça malzeme');
      const grid=box(form);
      const profile=field(grid,'Profil adı / kodu',old?.profile||'','text');
      const color=field(grid,'Renk adı / RAL / özel renk kodu',old?.color||'','text');
      const length=field(grid,'Parça boyu (mm)',old?.length??'','text');length.inputMode='decimal';
      const qty=field(grid,'Mevcut adet',old?.quantity??1);qty.min=1;qty.step='1';
      button(form,'Kaydet',()=>{
       try{
        const item=validate(profile.value,color.value,length.value,qty.value);
        const next=items.slice();if(old)next[index]=item;else next.push(item);
        persist(next);edit();render();notice.textContent='Parça kaydedildi.';
       }catch(error){notice.textContent=error.message;}
      });
      if(old)button(form,'Vazgeç',()=>edit());
     }
     search.oninput=render;edit();render();
    }catch(error){notice.textContent='Malzeme kayıtları açılamadı. '+error.message;}
   })();
  });
 }

 // Dictated cuts remain editable until confirmed.
 function voiceBatch(speech){
  const ones=['','bir','iki','uc','dort','bes','alti','yedi','sekiz','dokuz'],tens=['','on','yirmi','otuz','kirk','elli','altmis','yetmis','seksen','doksan'];
  function words(n){if(!n)return 'sifir';let out=[];if(n>=1000){const k=Math.floor(n/1000);if(k>1)out.push(words(k));out.push('bin');n%=1000;}if(n>=100){const k=Math.floor(n/100);if(k>1)out.push(ones[k]);out.push('yuz');n%=100;}if(n>=10)out.push(tens[Math.floor(n/10)]);if(n%10)out.push(ones[n%10]);return out.join(' ');}
  function wordNum(phrase){let total=0,part=0;for(const w of phrase.split(' ')){if(w==='bin'){total+=(part||1)*1000;part=0;}else if(w==='yuz')part=(part||1)*100;else if(w==='sifir'){}else if(ones.includes(w))part+=ones.indexOf(w);else if(tens.includes(w))part+=10*tens.indexOf(w);else throw Error('Sayı anlaşılmadı.');}const n=total+part;if(n>100000||words(n)!==phrase)throw Error('Sayıyı açık şekilde tekrar söyleyin.');return String(n);}
  if(!speech||speech.length>1000)throw Error('Kısa bir ölçü grubu söyleyin.');
  let s=speech.toLocaleLowerCase('tr-TR').replace(/ı/g,'i').normalize('NFD').replace(/\p{M}/gu,'');
  s=s.replace(/(?<!\d),(?!\d)|,(?=\s)|[.!?]+$/g,';').replace(/\b(?:ve|sonra|yeni satir|noktali virgul)\b/g,';').replace(/\bcarpi\b/g,'x').replace(/\b(?:milimetre|milim)\b/g,'mm').replace(/\b(?:tane|parca)\b/g,'adet');
  const vocab=[...ones.slice(1),...tens.slice(1),'sifir','yuz','bin'].join('|');
  s=s.replace(new RegExp('\\b(?:'+vocab+')(?:\\s+(?:'+vocab+'))*\\b','g'),phrase=>wordNum(phrase.replace(/\s+/g,' '))).replace(/(\d)\s+virgul\s+(\d)/g,'$1.$2').replace(/(\d),(\d)/g,'$1.$2');
  let count=0;
  const rows=s.split(/[;\r\n]+/).map(v=>v.trim()).filter(Boolean).map(line=>{
   let len,qty,m;
   if(m=line.match(/^(\d+)\s*adet\s+(\d+(?:\.\d+)?)\s*(?:mm)?$/)){len=m[2];qty=m[1];}
   else if(m=line.match(/^(\d+(?:\.\d+)?)\s*(?:mm)?\s*(?:x|×|\*)?\s+(\d+)\s*(?:adet)?$/)){len=m[1];qty=m[2];}
   else if(m=line.match(/^(\d+(?:\.\d+)?)\s*(?:mm)?\s*[x×*]\s*(\d+)\s*(?:adet)?$/)){len=m[1];qty=m[2];}
   else if(m=line.match(/^(\d+(?:\.\d+)?)\s*(?:mm)?$/)){len=m[1];qty='1';}
   else throw Error('Örnek: 1200 milimetre 4 adet, sonra 850 milimetre 2 adet.');
   number(len,.1,30000,'Kesim boyu');count+=number(qty,1,1000,'Adet',true);
   if(count>3000)throw Error('En fazla 3000 parça.');
   return len+' x '+qty;
  });
  if(!rows.length)throw Error('Ölçü anlaşılmadı.');
  return rows.join('\n');
 }
 function cuts(fromPhoto=false,saved={},fromFolder=false){
  show('Kesim Optimizasyonu Yap',parent=>{
   el(parent,'p','Fotoğraftan kesim listesi tara veya elle ölçü ekle. Taranan satırları hesaplamadan önce kontrol edin.');
   const grid=box(parent);
   const stocks=field(grid,'Ham stok boyları (mm)',saved.stocks||'6000','text');
   const kerf=field(grid,'Testere payı (mm)',saved.kerf??5);
   const photo=field(parent,'Kesim listesi fotoğrafı','','file');photo.accept='image/*';photo.multiple=true;
   const common=field(parent,'Ortak profil adı / kodu (elle girilen tüm kesimler)','','text');
   const batch=el(el(parent,'label','Toplu ölçüler · ölçü × adet [sol açı sağ açı]'),'textarea');
   batch.rows=5;batch.placeholder='1200 x 4\n850 x 2\n1000 x 1 45 0';
   el(parent,'p','Her satıra bir ölçü yazın veya Excel’den yapıştırın. Adet yazılmazsa 1, açılar yazılmazsa 0° kabul edilir.');
   const batchActions=el(parent,'div');
   const rows=el(parent,'div'),fields=[],out=el(parent,'div'),notice=status(parent);
   let nextPosition=1;
   const add=(code='',length='',quantity=1,position=null,left='',right='',name='',icon='',meta={})=>{
    const row=box(rows);
    if(icon){const preview=el(row,'img');preview.src=icon;preview.alt='Profil kesiti';preview.style.cssText='display:block;max-width:100%;height:160px;object-fit:contain;background:white';}
    const inputs=[field(row,'Profil kodu veya adı',code,'text'),field(row,'Kesim boyu (mm)',length),field(row,'Adet',quantity),field(row,'Poz',position===null?'Poz '+nextPosition++:position,'text'),field(row,'Sol kesim açısı (°)',left),field(row,'Sağ kesim açısı (°)',right),field(row,'Profil adı',name,'text')];
    inputs.icon=icon;inputs.meta=meta;fields.push(inputs);
    if(meta.manual){inputs[0].parentElement.style.display="none";inputs[6].parentElement.style.display="none";inputs[4].value=left||'0';inputs[5].value=right||'0';}
    button(row,'Kaldır',()=>{row.remove();fields.splice(fields.indexOf(inputs),1);});
   };
   (saved.rows||[]).forEach(row=>add(...row));
   button(batchActions,'Toplu ölçüleri ekle',()=>{
    try{
     if(!common.value.trim())throw Error('Ortak profil adını veya kodunu girin.');
     const parsed=batch.value.split(/[\r\n;]+/).filter(line=>line.trim()).map((line,i)=>{
      const p=line.trim().replace(/\s*[x×*]\s*/gi,' ').split(/\s+/);
      if(p.length>4)throw Error((i+1)+'. satır: ölçü × adet [sol açı sağ açı]');
      const l=number(p[0],.1,30000,'Kesim boyu'),q=number(p[1]??'1',1,1000,'Adet',true);
      const a=number((p[2]??'0').replace('°',''),-90,90,'Sol açı'),b=number((p[3]??'0').replace('°',''),-90,90,'Sağ açı');
      return [l,q,a,b];
     });
     if(!parsed.length)throw Error('En az bir ölçü girin.');
     if(parsed.reduce((n,r)=>n+r[1],0)>3000)throw Error('Bir planda en fazla 3000 parça kullanılabilir.');
     parsed.forEach(([l,q,a,b])=>add(common.value.trim(),l,q,null,a,b,'','',{manual:true}));
     batch.value='';notice.textContent=parsed.length+' ölçü satırı eklendi.';
    }catch(error){notice.textContent=error.message;}
   });
   el(parent,'small','Sesli örnek: 1200 milimetre 4 adet, sonra 850 milimetre 2 adet.');
   let recognition=null;
   const mic=button(batchActions,'🎙 Sesli ölçü gir',()=>{
    const Speech=window.SpeechRecognition||window.webkitSpeechRecognition;
    if(!Speech){notice.textContent='Bu tarayıcı ses tanımayı desteklemiyor. Klavye veya sistem diktesiyle toplu ölçü alanını kullanın.';batch.focus();return;}
    if(recognition){recognition.stop();return;}
    try{
     recognition=new Speech();recognition.lang='tr-TR';recognition.continuous=false;recognition.interimResults=false;
     mic.textContent='Dinleniyor… Durdur';notice.textContent='Ölçü ve adetleri söyleyin.';
     recognition.onresult=event=>{
      if(!batch.isConnected)return;
      const spoken=Array.from(event.results).map(r=>r[0].transcript).join(' ');
      try{const parsed=voiceBatch(spoken);batch.value=[batch.value.trim(),parsed].filter(Boolean).join('\n');notice.textContent='Sesli ölçüler hazır. Kontrol edip toplu ölçüleri ekleyin.';}
      catch(error){notice.textContent='Tanınan metin: '+spoken+' · '+error.message;batch.value=[batch.value.trim(),spoken].filter(Boolean).join('\n');}
     };
     recognition.onerror=()=>{if(batch.isConnected)notice.textContent='Ses tanıma açılamadı. Mikrofon iznini kontrol edin veya elle giriş yapın.';};
     recognition.onend=()=>{recognition=null;mic.textContent='🎙 Sesli ölçü gir';};
     recognition.start();
    }catch(error){recognition=null;mic.textContent='🎙 Sesli ölçü gir';notice.textContent='Ses tanıma kullanılamıyor.';}
   });
   const read=button(parent,'Yapay zekâ ile fotoğrafı tara',async()=>{
    const files=[...photo.files];
    if(!files.length){notice.textContent='Fotoğraf seçin.';return;}
    read.disabled=true;notice.textContent='Yapay zekâ belgeyi tarıyor…';
    try{
     const reports=[];for(const file of files)reports.push(await scanPhoto(file,'auto'));
     reconcileCatalogReports(reports);
     const lines=reports.flatMap(data=>data.rows||[]).filter(row=>row.code||row.name||row.length_tenths_mm);
     if(!lines.length)throw Error('Kesim satırı bulunamadı. Ölçüleri elle girebilirsin.');
     lines.forEach(row=>add(row.code||row.name||'',row.length_tenths_mm==null?'':row.length_tenths_mm/10,row.quantity??'',row.position||'',row.left_angle??'',row.right_angle??'',row.name||'',row.icon||'',row));
     notice.textContent='Bulunan satırları ve adetleri kontrol edin. '+(reports.map(data=>data.summary||'').join(' '));
    }catch(error){notice.textContent=error.message;}
    finally{read.disabled=false;}
   });
   button(parent,'Tek ölçü ekle',()=>{
    if(!common.value.trim()){notice.textContent='Önce ortak profil adını girin.';return;}
    add(common.value.trim(),'',1,null,0,0,'','',{manual:true});
   });
   button(parent,'Optimizasyon yap',()=>{
    out.replaceChildren();
    try{
     const stockValues=[...new Set(stocks.value.split(';').map(value=>number(value,.1,30000,'Ham stok')))];
     const angle=(input,manual)=>input.value.trim()===''?(manual?0:''):number(input.value,-90,90,'Kesim açısı');
     const material=fields.filter(([code,length,,,,,name])=>code.value.trim()||length.value.trim()||name.value.trim()).map(inputs=>{
      const [code,length,quantity,position,left,right,name]=inputs;
      if(inputs.meta?.manual){
       if(!common.value.trim())throw Error('Ortak profil adını veya kodunu girin.');
       code.value=common.value.trim();
      }
      if(!code.value.trim()&&!name.value.trim())throw Error('Her kesim için profil kodu veya adı girin.');
      if(inputs.meta?.logikal&&(!code.value.trim()||/^\d{3}$/.test(code.value.trim())))throw Error('LogiKal satırlarında gerçek profil kodu girin, 003 gibi değerler poz numarasıdır.');
      const raw=position.value.trim(),match=raw.match(/^(?:poz\s*[:.-]?\s*)?(\d{1,3})$/i);
      if(inputs.meta?.logikal&&!match)throw Error('Belgedeki poz numarasını girin (001, 002, 003…).');
      const entry=catalogEntry({...inputs.meta,code:code.value,name:name.value});
      const pos=inputs.meta?.logikal?match[1].padStart(3,'0'):raw;
      return {code:code.value.trim()||name.value.trim(),name:[name.value.trim(),entry?.system].filter(Boolean).join(' · '),catalogCode:entry?.code,icon:entry?.icon||(!inputs.meta?.catalogCode?inputs.icon:''),l:number(length.value,.1,30000,'Kesim boyu'),qty:number(quantity.value,1,1000,'Adet',true),position:pos,left:angle(left,inputs.meta?.manual),right:angle(right,inputs.meta?.manual)};
     });
     if(!material.length)throw Error('En az bir kesim satırı girin.');
     if(material.reduce((sum,part)=>sum+part.qty,0)>3000)throw Error('Bir planda en fazla 3000 parça kullanılabilir.');
     const plan=packing(material,stockValues,number(kerf.value,0,50,'Testere payı'));
     const tracking=cutProgress(plan);
     bars(out,plan,tracking,true);
     button(out,'Kesim planı PDF',()=>report('Profil kesim optimizasyonu',p=>bars(p,plan,tracking)));
     notice.textContent=plan.length+' stok çubuğu';
    }catch(error){notice.textContent=error.message;}
   });
  });
 }
 function restore(record){
  const fields=record.fields||{};
  if(fields.workspaceMode&&typeof fields.workspaceSnapshot==='string'){
   const state=JSON.parse(fields.workspaceSnapshot);
   const mode=fields.workspaceMode;
   if(['project','draw','opt','balcony','pvc','thermal','aldox','c60'].includes(mode)){
    actions.restoreHistory(mode,state);return;
   }
  }
  if(record.kind==='Cam m²'&&Number.isInteger(fields.count)){
   glass(Array.from({length:Math.min(300,fields.count)},(_,i)=>[fields['w'+i],fields['h'+i],fields['q'+i]]));return;
  }
  if(record.kind==='Optimizasyon'&&typeof fields.f3==='string'){
   cuts(false,{stocks:fields.f1,kerf:fields.f2,rows:fields.f3.split(/[\n;]+/).filter(Boolean).map(line=>[fields.f0,...line.split(/[×x*]/)])});return;
  }
  throw Error('Bu Android kaydı listelenebilir. Düzenlemek için telefondaki ilgili imalat ekranını kullanın.');
 }
 function recent(){
  show('Geçmiş',parent=>{
   let history={cursor:0,rows:[],more:true},localScenes=[];
   const search=field(parent,'Klasör veya işlem adı','','search'),out=el(parent,'div'),notice=status(parent);
   function draw(){
    out.replaceChildren();
    const query=search.value.trim().toLocaleLowerCase('tr');
    const rows=new Map(history.rows.map(row=>[row.id,row]));
    for(const scene of localScenes)if(!rows.has(scene.id)||scene.savedAt>=rows.get(scene.id).savedAt)rows.set(scene.id,scene);
    const sorted=[...rows.values()].sort((a,b)=>b.savedAt-a.savedAt);
    for(const record of sorted.filter(item=>(item.folder+' '+item.kind).toLocaleLowerCase('tr').includes(query))){
     const item=el(out,'div');item.className='actions';
     el(item,'span',record.folder||record.kind);
     el(item,'small',record.kind+' · '+new Date(record.savedAt).toLocaleString('tr-TR'));
     button(item,'Aç',()=>{try{restore(record);}catch(error){notice.textContent=error.message;}});
     const mode=record.fields?.workspaceMode;
     if(['project','draw','balcony','pvc','thermal','aldox','c60'].includes(mode)){
      button(item,'Çizim yap',()=>{
       try{
        const state=JSON.parse(record.fields.workspaceSnapshot);
        actions.openDrawing(mode==='project'?state.system:mode,mode==='project'?null:state);
       }catch(error){notice.textContent=error.message;}
      });
     }
    }
    more.hidden=!history.more;
    if(!out.children.length)el(out,'p','Görüntülenecek kayıt bulunamadı.');
   }
   async function load(reset=false){
    if(more.disabled)return;
    if(reset)history={cursor:0,rows:[],more:true};
    clear.disabled=more.disabled=true;notice.textContent='Eşitlenen kayıtlar okunuyor…';
    const drafts=ProfilXProjects.localSceneHistory().then(scenes=>{localScenes=scenes;draw();}).catch(()=>{});
    try{
     const response=await fetch('/api/desktop-history',{method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify({cursor:history.cursor,changes:[]})});
     if(!response.ok)throw Error('Eşitlenen işlem geçmişi alınamadı.');
     const result=await response.json();
     const byId=new Map(history.rows.map(row=>[row.id,row]));
     for(const row of result.entries){
      if(row.entry===null){byId.delete(row.id);continue;}
      try{byId.set(row.id,{...JSON.parse(row.entry),id:row.id});}catch(error){/* Ignore unreadable legacy records. */}
     }
     history={cursor:result.cursor,rows:[...byId.values()],more:result.more};
     notice.textContent='';draw();
    }catch(error){notice.textContent=error.message;}
    finally{await drafts;clear.disabled=more.disabled=false;}
   }
   const more=button(parent,'Daha fazla kayıt yükle',()=>load());
   const reload=button(parent,'Yenile',()=>load(true));
   const clear=button(parent,'Geçmişin tümünü sil',async()=>{
    if(!confirm('Eşitlenen işlem geçmişi ve bu tarayıcıdaki geçmiş listesi temizlensin mi?'))return;
    clear.disabled=more.disabled=reload.disabled=true;
    try{
     const response=await fetch('/api/desktop-history',{method:'POST',headers:{'Content-Type':'application/json'},
      body:JSON.stringify({cursor:0,changes:[],clear:true})});
     if(!response.ok)throw Error('Geçmiş silinemedi.');
     history={cursor:0,rows:[],more:false};
     await ProfilXProjects.clearLocalSceneHistory();
     localScenes=[];
     notice.textContent='Geçmiş temizlendi.';
    }catch(error){notice.textContent=error.message;}
    finally{clear.disabled=more.disabled=reload.disabled=false;draw();}
   });
   search.addEventListener('input',draw);
   draw();load();
  });
 }
 function tamRows(data,position,sideStock){
  const module=Math.floor((position.height-1)/3);
  const factors={WIDTH:position.width,PANEL:module,TWO:module*2,THREE:module*3,FIXED:0};
  const parts=data.profiles.filter(row=>row[5]>0).map(([code,name,section,base,offset,qty,stock])=>({
   code:code||name,name:name+(section?' · '+section:''),length:factors[base]+offset,qty,stock:stock<0?sideStock:stock
  }));
  const glass=data.glasses.map((name,i)=>({name:name+' · '+data.glassTypes[i],width:position.width-(i===0?141:145),
    height:module-data.glassOffsets[i],qty:1}));
  const accessory=[null,4*position.width-728,5*position.width,position.width,6*position.width-1104,12*(module*3+1)-2094];
  return {parts,glass,accessory};
 }
 function tambalkon(data){
  show('Albert Genau · Tam Balkon İmalat',parent=>{
   const edit=box(parent),name=field(edit,'Poz adı','Poz '+(positions.length+1),'text');
   const width=field(edit,'Dış en (mm)',2400),height=field(edit,'Dış boy (mm)',2290);
   const color=select(edit,'Profil rengi',data.colors),motor=select(edit,'Motor',data.motors);
   const side=field(edit,'Yan dikme stok boyu (mm)',6000);
   const out=el(parent,'div'),notice=status(parent);
   const current=()=>{
    if(!name.value.trim()||name.value.trim().length>40)throw Error('Poz adı 1–40 karakter olmalı.');
    return {name:name.value.trim(),width:number(width.value,850,4500,'Dış en',true),
     height:number(height.value,1200,4500,'Dış boy',true),color:Number(color.value),motor:Number(motor.value)};
   };
   const sideStock=()=>number(side.value,500,15000,'Yan dikme stok boyu',true);
   function detail(parent,position,stock){
    const result=tamRows(data,position,stock);
    el(parent,'h2',position.name+' · '+position.width+' × '+position.height+' mm');
    el(parent,'p',data.colors[position.color]+' · '+data.motors[position.motor]);
    table(parent,['Kod','Profil','Kesim (mm)','Adet','Stok (mm)'],result.parts.map(p=>[p.code,p.name,p.length,p.qty,p.stock||'—']));
    el(parent,'h3','Cam listesi');
    table(parent,['Cam','Net en (mm)','Net boy (mm)','Adet'],result.glass.map(g=>[g.name,g.width,g.height,g.qty]));
    el(parent,'h3','Aksesuar ve sarf');
    table(parent,['Aksesuar','Miktar'],data.accessories.map((part,i)=>[part,result.accessory[i]===null?'1 set':fmt.format(result.accessory[i]/1000)+' m']));
   }
   function render(){
    out.replaceChildren();
    for(const [index,position] of positions.entries()){
     const item=el(out,'details');el(item,'summary',position.name+' · '+position.width+' × '+position.height+' mm');
     detail(item,position,sideStock());
     button(item,'Pozu kaldır',()=>{positions.splice(index,1);render();});
    }
   }
   button(parent,'Poz ekle',()=>{
    try{
     if(positions.length>=50)throw Error('Bir planda en fazla 50 poz kullanılabilir.');
     const position=current();sideStock();
     positions.push(position);name.value='Poz '+(positions.length+1);render();notice.textContent='Poz eklendi.';
    }catch(error){notice.textContent=error.message;}
   });
   side.addEventListener('change',()=>{try{render();notice.textContent='';}catch(error){notice.textContent=error.message;}});
   button(parent,'Toplu imalat PDF',()=>{
    try{
     const stock=sideStock(),selected=positions.length?positions:[current()];
     const grouped=new Map();
     for(const position of selected)for(const part of tamRows(data,position,stock).parts.filter(p=>p.stock)){
      const key=JSON.stringify([part.stock,part.code,position.color]);
      const group=grouped.get(key)||{stock:part.stock,rows:[]};
      group.rows.push({code:part.code+' · '+data.colors[position.color],l:part.length,qty:part.qty});
      grouped.set(key,group);
     }
     const plan=[...grouped.values()].flatMap(group=>packing(group.rows,[group.stock],5));
     report('Albert Genau · Tam Balkon İmalat',p=>{
      selected.forEach(position=>detail(p,position,stock));
      el(p,'h2','5 mm testere payı ile stok optimizasyonu');bars(p,plan);
     });
    }catch(error){notice.textContent=error.message;}
   });
   button(parent,'3B çizimi aç',()=>{
    try{
     const position=current(),result=tamRows(data,position,sideStock());
     actions.openProject({name:position.name,system:'tam',series:'Albert Genau · Tam Balkon',
      width:position.width,height:position.height,panels:3,kerf:5,color:data.swatches[position.color],
      parts:result.parts.filter(part=>part.stock),glass:result.glass,preview3d:true});
    }catch(error){notice.textContent=error.message;}
   });
   const image=field(parent,'Tambalkon çizim fotoğrafı','','file');image.accept='image/*';
   const scan=button(parent,'Fotoğraftan ölçü oku',async()=>{
    if(!image.files[0]){notice.textContent='Önce bir çizim fotoğrafı seçin.';return;}
    scan.disabled=true;notice.textContent='Yapay zekâ belgeyi tarıyor…';
    try{
     const result=await scanPhoto(image.files[0],'drawing');
     if(result.width_tenths_mm!=null)width.value=String(result.width_tenths_mm/10);
     if(result.height_tenths_mm!=null)height.value=String(result.height_tenths_mm/10);
     notice.textContent='Dış ölçüleri kontrol edin. '+(result.summary||'');
    }catch(error){notice.textContent=error.message;}finally{scan.disabled=false;}
   });
   render();
  });
 }
 function dealer(){
  show('Albert Genau İmalat Kesim Listesi',parent=>{
   const form=el(parent,'form'),password=field(form,'Bayi şifresi','','password'),notice=status(form);
   password.autocomplete='off';password.required=true;password.maxLength=128;
   const submit=el(form,'button','Giriş yap');
   form.onsubmit=async event=>{
    event.preventDefault();submit.disabled=true;
    try{
     const response=await fetch('/api/desktop-dealer',{method:'POST',body:new URLSearchParams({password:password.value})});
     password.value='';
     if(!response.ok)throw Error(({401:'OptiProfil hesabınıza giriş yapın.',403:'Bayi şifresi hatalı.',429:'Bir süre sonra yeniden deneyin.'})[response.status]||'Bayi doğrulaması şu anda kullanılamıyor.');
     const privateCatalog=await response.json();
     if(!parent.isConnected||parent.hidden)return;
     show('Albert Genau İmalat Kesim Listesi',p=>{
      button(p,'Tam Balkon · Çizim ve imalat',()=>tambalkon(privateCatalog.tam));
      button(p,'Albert Genau Motor Kumanda Limit Ayarları',()=>motorGuides(privateCatalog));
      button(p,'Fotoğraftan kesim listesi oku',()=>cuts(true));
     });
    }catch(error){notice.textContent=error.message;}
    finally{submit.disabled=false;}
   };
  });
 }
 function init(callbacks){
  actions=callbacks;
  const menu=$('modulePicker');
  menu.setAttribute('aria-label','OptiProfil klasörleri');
  const main=menu.parentElement;
  root=document.createElement('section');
  root.id='desktopWorkshop';root.className='sheet controls';root.hidden=true;
  menu.after(root);
  const print=el(main,'section');print.id='desktopReport';print.hidden=true;
  window.addEventListener('afterprint',()=>{print.hidden=true;document.body.classList.remove('desktop-print');});
  button($('drawingToProduction'),'Albert Genau · Tam Balkon imalat',dealer);
  const folders=[
   ['production','Çizim ve 3B',[$('drawingToProductionTab')]],
   ['aldox','Aldox İmalat',[button(menu,'Çizim yap · Aldox',()=>actions.openJoinery('aldox'))]],
   ['c60','C60 İmalat',[button(menu,'Çizim yap · C60',()=>actions.openJoinery('c60'))]],
   ['optimization','Kesim Optimizasyonu Yap',[button(menu,'Kesim optimizasyonunu aç',actions.openOptimizationSetup),button(menu,'Kompozit Fire Optimizasyonu · Derz Çizimi',actions.composite),button(menu,'Elimizdeki Parça Malzemeler',pieceInventory)]],
   ['projects','Projeler ve kayıtlar',[button(menu,'Geçmiş',recent)]],
   ['tools','Hesap ve atölye araçları',[
    button(menu,'Katalog ve Atölye Araçları',actions.tools),
    button(menu,'Cam m² hesaplama',()=>glass()),
    button(menu,'Gelişmiş Hesap Makinesi',actions.calculator)]]
  ];
  for(const [kind,title,items] of folders){
   const section=el(menu,'section');section.className='module-group module-group--'+kind;
   const heading=el(section,'div');heading.className='web-folder-heading';
   el(heading,'h2',title);
   if(kind==='tools')button(heading,'Kullanım kılavuzu',guide).className='web-guide';
   const group=el(section,'div');group.className='module-picker web-folder-buttons';group.append(...items);
   for(const item of items){
    const arrow=el(item,'i','↗');
    arrow.setAttribute('aria-hidden','true');
   }
   if(kind==='production'){
    const spectrum=el(section,'div');spectrum.className='workspace-spectrum';
    spectrum.setAttribute('aria-hidden','true');
    for(const height of [24,42,60,32,73,91,50,67,100,44,74,54,33,59,41,22]){
     el(spectrum,'i').style.setProperty('--band-height',height+'%');
    }
   }
  }
  const directory=$('workspaceDirectoryNav');
  const directories=el(main,'details');directories.className='web-directories module-group module-group--directories';
  el(directories,'summary','Müşteri ve firma rehberleri');
  directory.classList.add('web-folder-buttons');
  directories.append(directory);
  menu.after(directories);
 }
 return {init,openCutOptimization:fromPhoto=>cuts(fromPhoto,{},true),openPieceInventory:pieceInventory};
})();
