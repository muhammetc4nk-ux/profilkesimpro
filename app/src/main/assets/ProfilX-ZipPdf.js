const ProfilXZipPdf=(()=>{
 const encode=s=>new TextEncoder().encode(s);
 const number=n=>Number(n).toLocaleString('tr-TR',{maximumFractionDigits:2});
 function pdf(pages){
  const pieces=[], offsets=[0];let size=0;
  const add=value=>{const bytes=typeof value==='string'?encode(value):value;pieces.push(bytes);size+=bytes.length;};
  const obj=(id,content,stream)=>{
   offsets[id]=size;add(id+' 0 obj\n'+content);
   if(stream){add('\nstream\n');add(stream);add('\nendstream');}
   add('\nendobj\n');
  };
  add('%PDF-1.4\n');
  obj(1,'<</Type /Catalog /Pages 2 0 R>>');
  obj(2,'<</Type /Pages /Count '+pages.length+' /Kids ['+pages.map((_,i)=>(3+i*3)+' 0 R').join(' ')+']>>');
  pages.forEach((image,i)=>{
   const id=3+i*3,draw=encode('q 595 0 0 842 0 0 cm /Picture Do Q\n');
   obj(id,'<</Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources <</XObject <</Picture '+(id+1)+' 0 R>>>> /Contents '+(id+2)+' 0 R>>');
   obj(id+1,'<</Type /XObject /Subtype /Image /Width 1190 /Height 1684 /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length '+image.length+'>>',image);
   obj(id+2,'<</Length '+draw.length+'>>',draw);
  });
  const start=size;add('xref\n0 '+offsets.length+'\n0000000000 65535 f \n');
  offsets.slice(1).forEach(offset=>add(String(offset).padStart(10,'0')+' 00000 n \n'));
  add('trailer\n<</Size '+offsets.length+' /Root 1 0 R>>\nstartxref\n'+start+'\n%%EOF\n');
  return new Blob(pieces,{type:'application/pdf'});
 }
 function render(report){
  const pages=[];let canvas,ctx,y;
  function line(value,x,at,size=12,bold=false){
   ctx.fillStyle='#17334a';ctx.font=(bold?'700 ':'400 ')+size+'px Arial, sans-serif';ctx.fillText(value,x,at);
  }
  function flush(){
   if(!canvas)return;
   const jpeg=atob(canvas.toDataURL('image/jpeg',.88).split(',')[1]);
   pages.push(Uint8Array.from(jpeg,c=>c.charCodeAt(0)));
  }
  function page(){
   flush();canvas=document.createElement('canvas');canvas.width=1190;canvas.height=1684;
   ctx=canvas.getContext('2d');ctx.scale(2,2);ctx.fillStyle='#fff';ctx.fillRect(0,0,595,842);
   line('OptiProfil  /  ZIP perde çizimi',34,49,23,true);line(report.name,34,74,14,true);
   line('Sayfa '+(pages.length+1),510,816,9);y=103;
  }
  const reserve=height=>{if(y+height>783)page();};
  function paragraph(value){
   const words=String(value||'').split(/\s+/);let row='';
   for(const word of words){
    ctx.font='12px Arial, sans-serif';
    if(row&&ctx.measureText(row+' '+word).width>520){reserve(18);line(row,34,y);y+=18;row='';}
    row+=(row?' ':'')+word;
   }
   if(row){reserve(18);line(row,34,y);y+=18;}
  }
  page();
  for(const layer of report.layers){
   reserve(180);line(layer.title,34,y,16,true);y+=24;
   paragraph(layer.details);paragraph(layer.fabric);paragraph(layer.note);
   const w=layer.width,h=layer.height,scale=98/Math.max(w,h),fw=w*scale,fh=h*scale,x=49+(105-fw)/2,top=y+5;
   ctx.fillStyle=layer.fabricColor;ctx.fillRect(x,top,fw,fh);
   ctx.strokeStyle=layer.profileColor;ctx.lineWidth=4;ctx.strokeRect(x,top,fw,fh);
   line('Dış en  '+number(w)+' mm',177,top+20,12,true);line('Dış boy  '+number(h)+' mm',177,top+43,12,true);
   y+=119;
   if(!layer.parts.length)continue;
   reserve(55);line(layer.partial?'Katalogda doğrulanan kesimler':'Profil kesim listesi',34,y,13,true);y+=22;
   const headers=[['Kesit',34],['Kod',78],['Profil',170],['Kesim (mm)',355],['Adet',454],['Stok (mm)',503]];
   headers.forEach(([label,x])=>line(label,x,y,10,true));y+=8;
   for(const part of layer.parts){
    reserve(37);
    ctx.fillStyle='#e8f1f5';ctx.fillRect(34,y,527,1);
    if(part.path){ctx.save();ctx.translate(36,y+2);ctx.scale(.57,.57);ctx.strokeStyle='#24485a';ctx.lineWidth=2;ctx.stroke(new Path2D(part.path));ctx.restore();}
    line(part.code,78,y+20,10,true);line(part.name,170,y+20,10);
    line(number(part.length),355,y+20,11,true);line(String(part.qty),454,y+20,10);line(number(part.stock),503,y+20,10);y+=33;
   }
   y+=22;
  }
  if(report.bars.length){
   reserve(80);line('Çubuk optimizasyonu',34,y,15,true);y+=23;
   paragraph('Kırmızı  kesim    ·    Sarı  testere payı    ·    Yeşil  kalan');
   for(const bar of report.bars){
    reserve(47);line(bar.code+'  ·  '+bar.color+'  ·  '+bar.index+'. çubuk  ·  '+number(bar.stock)+' mm',34,y,10,true);y+=7;
    let x=34;
    const segment=(color,length)=>{if(length<=0)return;const w=527*length/bar.stock;ctx.fillStyle=color;ctx.fillRect(x,y,w,10);x+=w;};
    for(const cut of bar.cuts){segment('#c92b42',cut);segment('#e8b02d',bar.kerf);}
    segment('#25945d',bar.left);
    y+=24;line('Kalan '+number(bar.left)+' mm  ·  '+bar.cuts.length+' kesim',34,y,10);y+=17;
   }
  }
  flush();return pdf(pages);
 }
 return {render,pdf};
})();
