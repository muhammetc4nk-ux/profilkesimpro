'use strict';

const SlidingReport=(()=>{
 const profiles=[
  ['B15082','42×123 Kasa üst profili',2634,2,'','M2 15H38V17H2Z M5 15V6 M15 15V6 M25 15V6 M35 15V6'],
  ['B15083','11×123 Yan dikme profili',2400,2,'','M2 8H38V12H2Z M28 8V12'],
  ['B15085','96×26 Kanat profili',831,6,'','M3 5H37 M3 15H37 M20 5V15 M26 5V15 M35 5V15'],
  ['B15086','31×34 Kanat çektirme profili',2342,4,'','M8 4H29V16H8 M11 7H25V13H11'],
  ['B15087','33×19 Yan birleşim kilit karşılık profili',2378,2,'','M8 5H32V15H8Z M12 5V8 M12 12V15 M28 5V8 M28 12V15'],
  ['B15081','33×22 Yatay ayar profili',0,0,'','M30 4H10V16H30 M14 4V16'],
  ['B15099','70×44 Çektirmeli kilit ara dikme profili',2342,2,'','M6 4H31 M14 4V16H31 M14 12H25V7H30'],
  ['B15088','59×27 Orta birleşim kilit karşılık profili',0,0,'','M6 5H32V12H15V17H6Z M16 8H28'],
  ['B15092','42×36 Tek ray profili · Alt–üst',0,0,'45° / 45°','M6 12H23V16H6Z M23 12V5 M20 5C20 2 26 2 26 5'],
  ['B15092','42×36 Tek ray profili · Yanlar',0,0,'45° / 45°'],
  ['B15091','8×11 Tek ray kapak profili · Alt–üst',0,0,'45° / 45°','M12 6H24V16H12 M10 7V10H21 M10 15V12H21'],
  ['B15091','8×11 Tek ray kapak profili · Yanlar',0,0,'45° / 45°']
 ];
 const colors=[
  ['Antrasit gri','#383e42'],['Natürel','#bdbfc0'],['Bronz','#87684e'],['Özel renk / RAL','#8492a0']
 ];
 const catalog='https://www.albertgenau.com/tr/E-Kataloglar-Albert-Genau-Cambalkon';
 const brochure='https://www.albertgenau.com/upload/Node/27104/files/Isicamli_Esikli_Surme_Cambalkon.pdf';
 const fmt=new Intl.NumberFormat('tr-TR',{maximumFractionDigits:2});
 const ns='http://www.w3.org/2000/svg';
 const el=(p,tag,label)=>{const n=document.createElement(tag);if(label!=null)n.textContent=label;p.append(n);return n;};
 const button=(p,title,fn)=>{const b=el(p,'button',title);b.type='button';b.onclick=fn;return b;};
 const svg=(parent,w,h)=>{
  const root=document.createElementNS(ns,'svg');root.setAttribute('viewBox','0 0 '+w+' '+h);parent.append(root);
  return (tag,attrs,text)=>{
   const item=document.createElementNS(ns,tag);Object.entries(attrs).forEach(([k,v])=>item.setAttribute(k,v));
   if(text!=null)item.textContent=text;root.append(item);return item;
  };
 };
 function field(p,label,value='',type='text'){
  const input=el(el(p,'label',label),'input');input.type=type;input.value=value;
  if(type==='number'){input.step='any';input.inputMode='decimal';}
  return input;
 }
 function select(p,label,options){
  const input=el(el(p,'label',label),'select');
  input.setAttribute('aria-label',label);
  for(const [value,name] of options)el(input,'option',name).value=value;
  return input;
 }
 function table(p,headers){
  const wrap=el(p,'div');wrap.className='sliding-table';
  const table=el(wrap,'table'),head=el(el(table,'thead'),'tr'),body=el(table,'tbody');
  headers.forEach(label=>el(head,'th',label).scope='col');
  return ()=>el(body,'tr');
 }
 function minmax(input,min,max,integer=false){
  const n=input.valueAsNumber;
  if(!Number.isFinite(n)||n<min||n>max||(integer&&!Number.isInteger(n)))throw Error(input.getAttribute('aria-label')||input.parentNode.textContent);
  return n;
 }
 const tenths=v=>Number.isInteger(v)&&v>=0?v/10:'';
 const codeKey=value=>String(value||'').toUpperCase().replace(/[^A-Z0-9]/g,'');
 const cleanNumber=text=>Number(text.replace(',','.'));
 function readText(text){
  const start=text.search(/CAM\s+[ÖO]L[ÇC][ÜU]LER[İI]/i),profileStart=text.search(/PROF[İI]L\s+KES[İI]M/i);
  const glassLines=start>=0?text.slice(start,profileStart>start?profileStart:undefined):'';
  const glass=[...glassLines.matchAll(/(\d{2,5}(?:[,.]\d+)?)\s*[x×]\s*(\d{2,5}(?:[,.]\d+)?)[\s\S]{0,90}?(\d{1,3})\s*ADET/gi)].map(m=>({
   width_tenths_mm:Math.round(cleanNumber(m[1])*10),height_tenths_mm:Math.round(cleanNumber(m[2])*10),quantity:Number(m[3]),
   type:m[0].match(/\d\s*\+\s*\d{1,2}\s*\+\s*\d/)?.[0]||''
  }));
  const lines=text.split(/(?=B\s*15\s*\d{3})/i).slice(1);
  const rows=lines.flatMap(line=>{
   const match=line.match(/^(B\s*15\s*\d{3})\s*[-–]*([\s\S]*?)\s+(\d+(?:[,.]\d+)?)\s*mm\s*(\d+)\s*ADET/i);
   if(!match)return [];
   const first={code:codeKey(match[1]),name:match[2].replace(/\s+/g,' ').trim(),length_tenths_mm:Math.round(cleanNumber(match[3])*10),quantity:Number(match[4])};
   const next=line.slice(match[0].length).match(/(Yanlar|Alt\s*[-–]\s*[ÜU]st)\s+(\d+(?:[,.]\d+)?)\s*mm\s*(\d+)\s*ADET/i);
   return next?[first,{code:first.code,name:next[1],length_tenths_mm:Math.round(cleanNumber(next[2])*10),quantity:Number(next[3])}]:[first];
  });
  return {rows,glass};
 }
 function openCatalog(url){
  if(window.ProfilX?.serviceManual)window.ProfilX.serviceManual(url);
  else window.open(url,'_blank','noopener,noreferrer');
 }
 function section(parent,row){
  if(/^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(row.section||'')){
   const image=el(parent,'img');image.src=row.section;image.alt=row.code+' kesiti';return;
  }
  const path=profiles.find(p=>p[0]===codeKey(row.code)&&p[5])?.[5];
  if(!path){el(parent,'span','—');return;}
  svg(parent,40,20)('path',{d:path,fill:'none',stroke:'currentColor','stroke-width':1.1,'stroke-linejoin':'round'});
 }
 function mount(root,pack,getOcr){
  const form=el(root,'div');form.className='sliding-form controls';
  const actions=el(form,'div');actions.className='project-tools-actions';
  const status=el(form,'p');status.setAttribute('role','status');
  const input=el(form,'input');input.type='file';input.accept='image/*';input.hidden=true;
  const preview=el(form,'img');preview.hidden=true;preview.alt='Taranacak rapor';
  const sizes=el(form,'div');sizes.className='project-tools-fields';
  const job=field(sizes,'Poz / iş adı'),width=field(sizes,'Dış genişlik (mm)','','number'),height=field(sizes,'Dış yükseklik (mm)','','number');
  const count=field(sizes,'Cam kanat adedi',3,'number');
  const direction=select(sizes,'Camların dışa doğru sıralanması',[
   ['right-left','Sağdan sola doğru dışarı gider'],['left-right','Soldan sağa doğru dışarı gider']
  ]);
  const stock=field(sizes,'Stok profil boyu (mm)',6000,'number'),kerf=field(sizes,'Testere payı (mm)',3,'number');
  const finish=select(sizes,'Profil rengi',colors.map(([name])=>[name,name]));
  const custom=field(sizes,'Özel renk kodu');custom.parentNode.hidden=true;
  const palette=el(form,'div');palette.className='project-tools-actions';
  for(const [name,color] of colors.slice(0,3)){
   const chip=button(palette,name,()=>{finish.value=name;finish.dispatchEvent(new Event('change'));invalidate();});
   chip.style.setProperty('--finish',color);chip.className='sliding-swatch';
  }
  const finishLabel=el(form,'p','Renk örnekleri ekran temsilidir. Siparişte üretici numunesini esas alın.');
  finishLabel.className='subtle';
  button(palette,'Albert Genau katalogları',()=>openCatalog(catalog));
  button(palette,'SlideMaster Twin teknik broşür',()=>openCatalog(brochure));
  finish.onchange=()=>{custom.parentNode.hidden=finish.value!==colors[3][0];};
  const glassBox=el(form,'section'),cutBox=el(form,'section');
  const verify=el(el(form,'label',' Okunan cam ve profil satırlarını kaynak raporla karşılaştırdım.'),'input');
  verify.type='checkbox';verify.parentNode.prepend(verify);
  const print=el(root,'section');print.id='slidingPrint';print.hidden=true;
  let rows=[],glass=[],source='',scanMode='',scanFile=null,photoUrl='',scanId=0;

  const invalidate=()=>{
   verify.checked=false;print.hidden=true;
   print.replaceChildren();pdf.disabled=true;
  };
  function editCell(tr,record,key,title,type='text'){
   const td=el(tr,'td'),input=el(td,'input');input.type=type;input.value=record[key]??'';
   input.setAttribute('aria-label',title);
   if(type==='number'){input.step='any';input.min='0';input.inputMode='decimal';}
   input.oninput=()=>{record[key]=input.value;invalidate();};
  }
  function editTables(){
   glassBox.replaceChildren();cutBox.replaceChildren();
   el(glassBox,'h3','Cam sipariş listesi');
   const grow=table(glassBox,['Cam tipi','En (mm)','Boy (mm)','Adet','']);
   glass.forEach((item,i)=>{
    const tr=grow();
    for(const [k,title,t] of [['type','Tip'],['w','En','number'],['h','Boy','number'],['qty','Adet','number']])
     editCell(tr,item,k,'Cam '+(i+1)+' '+title,t);
    button(el(tr,'td'),'Sil',()=>{glass.splice(i,1);editTables();invalidate();});
   });
   button(glassBox,'Cam satırı ekle',()=>{glass.push({});editTables();invalidate();});
   el(cutBox,'h3','Profil kesim listesi');
   const crow=table(cutBox,['Kesit','Kod','Profil / konum','Kesim (mm)','Adet','Sol / sağ açı','']);
   rows.forEach((item,i)=>{
    const tr=crow();section(el(tr,'td'),item);
    for(const [k,title,t] of [['code','Kod'],['label','Profil'],['l','Kesim','number'],['qty','Adet','number'],['angle','Açı']])
     editCell(tr,item,k,'Profil '+(i+1)+' '+title,t);
    button(el(tr,'td'),'Sil',()=>{rows.splice(i,1);editTables();invalidate();});
   });
   button(cutBox,'Profil satırı ekle',()=>{rows.push({});editTables();invalidate();});
  }
  function importReport(data,error){
   if(!data){status.textContent=error||'Rapor okunamadı.';return;}
   const extras=data.local_text?readText(data.local_text):{};
   const cuts=data.rows?.length?data.rows:extras.rows||[];
   const glasses=data.glass?.length?data.glass:extras.glass||[];
   if(!cuts.length&&!glasses.length){status.textContent='Tablo satırı bulunamadı. Daha yakın bir fotoğraf deneyin veya elle girin.';return;}
   rows=cuts.map(p=>({code:p.code,label:p.name,l:tenths(p.length_tenths_mm),qty:p.quantity??'',
    angle:codeKey(p.code)==='B15092'||codeKey(p.code)==='B15091'?'45° / 45°':(p.name?.match(/\d{1,3}\s*°\s*\/\s*\d{1,3}\s*°/)?.[0]||''),section:p.section,note:p.note}));
   if(rows.some(row=>profiles.some(p=>p[0]===codeKey(row.code)))){
    const occurrences=new Map();
    for(const row of rows)occurrences.set(codeKey(row.code),(occurrences.get(codeKey(row.code))||0)+1);
    for(const [code,label,,,angle] of profiles){
     const count=occurrences.get(code)||0;
     if(count)occurrences.set(code,count-1);
     else rows.push({code,label,l:'',qty:'',angle,note:'Fotoğrafta okunmadı. Kaynaktan doğrulayın veya satırı kaldırın.'});
    }
   }
   glass=glasses.map(g=>({w:tenths(g.width_tenths_mm),h:tenths(g.height_tenths_mm),qty:g.quantity??'',type:g.type}));
   if(data.width_tenths_mm>0)width.value=tenths(data.width_tenths_mm);
   if(data.height_tenths_mm>0)height.value=tenths(data.height_tenths_mm);
   if(data.panels>0)count.value=data.panels;
   source=data.summary||'Fotoğraftan tarandı.';
   status.textContent=source+' Boş ya da belirsiz alanları kaynaktan kontrol edin.';
   editTables();invalidate();
  }
  window.receiveProfilXSliding=importReport;
  function pick(ai){
   if(window.ProfilX?.scanSliding){window.ProfilX.scanSliding(ai);return;}
   scanMode=ai?'ai':'local';input.value='';input.click();
  }
  button(actions,'Fotoğraftan tara',()=>pick(false));
  button(actions,'Yapay zekâ ile tara',()=>pick(true));
  button(actions,'Örnek rapor satırlarını yükle',()=>{
   if(rows.length&&!window.confirm('Mevcut satırlar örnek raporla değiştirilsin mi?'))return;
   rows=profiles.map(([code,label,l,qty,angle])=>({code,label,l,qty,angle}));
   glass=[{w:'',h:2180,qty:3,type:'4+12+4 Isıcam'}];
   width.value='';height.value=2400;count.value=3;finish.value=colors[0][0];finish.onchange();
   source='Örnek SlideMaster Twin raporu. Dış eni ve cam enini asıl belgeden doğrulayın.';
   status.textContent=source;editTables();invalidate();
  });
  const send=button(actions,'Önizlenen fotoğrafı Gemini’ye gönder',async()=>{
   if(!scanFile)return;
   if(!window.confirm('Fotoğraf Google Gemini’ye gönderilecek. Müşteri bilgileri görünüyorsa önce fotoğrafı kırpın. Devam edilsin mi?'))return;
   const request=++scanId;send.disabled=true;
   try{
    const image=await createImageBitmap(scanFile);
    const ratio=Math.min(1,2400/Math.max(image.width,image.height));
    const canvas=document.createElement('canvas');
    canvas.width=Math.round(image.width*ratio);canvas.height=Math.round(image.height*ratio);
    canvas.getContext('2d').drawImage(image,0,0,canvas.width,canvas.height);image.close();
    const jpeg=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.85));
    if(!jpeg)throw Error('Fotoğraf hazırlanamadı.');
    const response=await fetch('/api/cut-vision',{method:'POST',headers:{'Content-Type':'image/jpeg','X-ProfilX-Cut-Vision-Provider':'gemini','X-ProfilX-Vision-Mode':'sliding'},body:jpeg});
    if(!response.ok)throw Error('Gemini taraması açılamadı ('+response.status+').');
    const data=await response.json();
    if(request!==scanId)return;
    for(const row of data.rows||[]){
     const box=row.section_box;
     if(!box)continue;
     const [t,l,b,r]=box,[x,y,w,h]=[l*canvas.width/1000,t*canvas.height/1000,(r-l)*canvas.width/1000,(b-t)*canvas.height/1000];
     if(w<3||h<3)continue;
     const crop=document.createElement('canvas');crop.width=Math.round(w);crop.height=Math.round(h);
     crop.getContext('2d').drawImage(canvas,x,y,w,h,0,0,crop.width,crop.height);
     row.section=crop.toDataURL('image/jpeg',.78);
    }
    importReport(data,'');
   }catch(error){if(request===scanId)status.textContent=error.message;}
   finally{send.disabled=false;}
  });
  send.hidden=true;
  input.onchange=async()=>{
   const request=++scanId;scanFile=input.files[0];
   if(scanFile&&scanFile.size>25*1024*1024){scanFile=null;send.hidden=true;status.textContent='25 MB altında bir fotoğraf seçin.';return;}
   if(!scanFile)return;
   if(photoUrl)URL.revokeObjectURL(photoUrl);
   photoUrl=URL.createObjectURL(scanFile);preview.src=photoUrl;preview.hidden=false;
   send.hidden=scanMode!=='ai';
   if(scanMode==='ai'){status.textContent='Fotoğrafı kontrol edip Gemini’ye gönderin.';return;}
   status.textContent='Fotoğraf yerel olarak taranıyor…';
   try{
    const text=await getOcr(scanFile);
    if(request===scanId)importReport(readText(text),'');
   }catch(e){if(request===scanId)status.textContent='Yerel OCR paketi açılamadı. Yapay zekâ taramasını veya elle girişi kullanın.';}
  };
  sizes.oninput=invalidate;
  verify.onchange=()=>{pdf.disabled=!verify.checked||print.hidden;};
  button(form,'Çizim ve kesim planını hazırla',()=>{
   try{generate();status.textContent='Çizim ve kesim planı hazır.';}
   catch(error){print.hidden=true;pdf.disabled=true;status.textContent='Kontrol edin: '+error.message;}
  });
  const pdf=button(form,'Detaylı PDF oluştur',()=>{
   document.body.classList.add('sliding-print');
   if(window.ProfilX)window.ProfilX.print('Albert Genau Sürme İmalat Raporu');
   else window.print();
  });
  pdf.disabled=true;
  function rowNumber(value,min,max,label,integer=false){
   if(String(value??'').trim()==='')throw Error(label+' boş.');
   const n=Number(value);
   if(!Number.isFinite(n)||n<min||n>max||(integer&&!Number.isInteger(n)))throw Error(label+' geçersiz.');
   return n;
  }
  function generate(){
   const w=minmax(width,1,100000),h=minmax(height,1,100000),n=minmax(count,1,24,true);
   const barLength=minmax(stock,1,20000),saw=minmax(kerf,0,100);
   const label=finish.value===colors[3][0]?custom.value.trim():finish.value;
   if(!label)throw Error('Özel renk kodu eksik.');
   if(!rows.length||!glass.length)throw Error('Cam ve profil tablolarında satır bulunmalı.');
   const glasses=glass.map((g,i)=>({...g,w:rowNumber(g.w,1,100000,'Cam '+(i+1)+' eni'),h:rowNumber(g.h,1,100000,'Cam '+(i+1)+' boyu'),qty:rowNumber(g.qty,1,3000,'Cam '+(i+1)+' adedi',true)}));
   if(glasses.some(g=>!String(g.type||'').trim()))throw Error('Her cam satırında cam tipi girilmeli.');
   if(glasses.reduce((sum,g)=>sum+g.qty,0)!==n)throw Error('Cam sipariş adedi ile çizimdeki kanat adedi farklı.');
   const cuts=rows.map((r,i)=>{
    const code=codeKey(r.code),name=String(r.label||'').trim();
    if(!code||!name)throw Error('Profil '+(i+1)+' kodu veya adı eksik.');
    const qty=rowNumber(r.qty,0,1000,'Profil '+(i+1)+' adedi',true);
    return {...r,code,label:name,qty,l:rowNumber(r.l,qty?1:0,100000,'Profil '+(i+1)+' kesim ölçüsü'),id:i+1};
   });
   if(cuts.reduce((sum,r)=>sum+r.qty,0)>2000)throw Error('Plan başına en fazla 2000 parça.');
   if(!cuts.some(r=>r.qty))throw Error('En az bir kesilecek profil girin.');
   const plans=pack(cuts,barLength,saw);
   const long=plans.flatMap(p=>p.tooLong);
   if(long.length)throw Error('Stok boyuna sığmayan profil: '+long.map(p=>p.code+' '+fmt.format(p.l)+' mm').join(', '));
   print.replaceChildren();print.hidden=false;
   el(print,'h2','Albert Genau · SlideMaster Twin Sürme İmalat Raporu');
   if(job.value.trim())el(print,'p','Poz: '+job.value.trim());
   el(print,'p','Dış ölçü: '+fmt.format(w)+' × '+fmt.format(h)+' mm · '+n+' kanat · Renk: '+label);
   el(print,'p',direction.selectedOptions[0].textContent);
   drawLayout(print,w,h,n,direction.value,colors.find(([name])=>name===finish.value)?.[1]||'#8492a0');
   el(print,'p','Kesim ölçüleri kaynak rapordan veya elle girilen satırlardan alınır. Dış ölçüler çizimi günceller.');
   if(source)el(print,'p','Kaynak: '+source);
   const gt=table(print,['Cam','Tip','En (mm)','Boy (mm)','Adet']);
   glasses.forEach((g,i)=>{
    const tr=gt();
    [i+1,g.type,fmt.format(g.w),fmt.format(g.h),g.qty].forEach(v=>el(tr,'td',String(v)));
   });
   const ct=table(print,['Kesit','Kod','Profil / konum','Kesim (mm)','Adet','Sol / sağ açı','Tarama notu']);
   for(const r of cuts){
    const tr=ct();section(el(tr,'td'),r);
    [r.code,r.label,fmt.format(r.l),r.qty,r.angle||'—',r.note||'—'].forEach(v=>el(tr,'td',String(v)));
   }
   el(print,'p','Fotoğraftan alınan kesitler varsa kullanılır. Diğer gösterimler kesit şemasıdır.');
   el(print,'h3','Profil çubukları, testere geçişleri ve fire');
   el(print,'p','Stok: '+fmt.format(barLength)+' mm · Her kesim için testere: '+fmt.format(saw)+' mm · Kırmızı: testere payı · Gri: kalan');
   for(const plan of plans.filter(p=>p.bars.length)){
    el(print,'h4',plan.code+' · '+plan.bars.length+' boy'+(plan.optimal?'':' · önerilen yerleşim'));
    plan.bars.forEach((bar,i)=>drawBar(print,i,bar,barLength,saw));
   }
   pdf.disabled=!verify.checked;
  }
  editTables();
 }
 function drawLayout(p,w,h,n,direction,color){
  const ratio=Math.min(520/w,170/h),width=w*ratio,height=h*ratio;
  const draw=svg(p,560,250),x=20,y=24,step=width/n;
  const reverse=direction==='right-left';
  for(let i=0;i<n;i++){
   const px=x+i*step;
   draw('rect',{x:px,y,width:step,height,fill:'#b9e7f2',stroke:color,'stroke-width':2});
   if(step>20)draw('text',{x:px+step/2,y:y+height/2,'text-anchor':'middle','font-size':13,fill:'#0b2732'},String(reverse?n-i:i+1));
  }
  draw('text',{x:20,y:y+height+20,'font-size':13,fill:'#124052'},'Dış en '+fmt.format(w)+' mm · Boy '+fmt.format(h)+' mm');
  for(let i=0;i<n;i++){
   const start=x+i*step,dy=reverse?n-1-i:i;
   draw('line',{x1:start,x2:start+step,y1:226-dy*1.25,y2:226-dy*1.25,stroke:color,'stroke-width':2});
  }
  draw('text',{x:20,y:245,'font-size':12,fill:'#124052'},reverse?'← Dışa doğru · sağdan sola':'Dışa doğru · soldan sağa →');
 }
 function drawBar(p,i,bar,stock,kerf){
  const card=el(p,'article');card.className='sliding-bar';
  const left=bar.left/100,scale=680/stock;
  el(card,'p',(i+1)+'. boy · Kalan '+fmt.format(left)+' mm · '+bar.pieces.length+' testere geçişi');
  const draw=svg(card,680,34);
  draw('rect',{x:0,y:3,width:680,height:26,fill:'#cbd5e1'});
  let x=0;
  bar.pieces.forEach((r,index)=>{
   const width=r.l*scale;
   draw('rect',{x,y:3,width,height:26,fill:index%2?'#60a5fa':'#2dd4bf',stroke:'#123047','stroke-width':.5});
   if(width>45)draw('text',{x:x+width/2,y:21,'text-anchor':'middle','font-size':12,fill:'#10202d'},fmt.format(r.l));
   x+=width;
   if(kerf>0)draw('rect',{x,y:3,width:kerf*scale,height:26,fill:'#ef4444',stroke:'#ef4444','stroke-width':.35});
   x+=kerf*scale;
  });
  const add=table(card,['Sıra','Parça','Kesim (mm)','Sol / sağ açı','Testere (mm)']);
  bar.pieces.forEach((r,index)=>{const tr=add();[index+1,r.label,fmt.format(r.l),r.angle||'—',fmt.format(kerf)].forEach(v=>el(tr,'td',String(v)));});
 }
 return {mount};
})();
