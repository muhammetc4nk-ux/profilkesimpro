/* Catalogue values are kept with their model, mounting type and measurement reference. */
const ProfilXFabrication = (() => {
 const fenestra='https://fenestra.si/wp-content/uploads/2024/11/Repromaterial-Komarniki-2022-EN.pdf#page=127';
 const rollease='https://device.report/m/b057bade39c03b0387a1621cb76808fa1137ece79daf8cb8e2e6e7dcc1137c07.pdf#page=6';
 const ferrini='https://ferrini.com/zip-perde-profil-aksesuar.php';
 const extreme='https://www.rolleaseacmedacontract.com/wp-content/uploads/2022/10/s100-zipscreen-extreme_ps_gl_v2-05a5e8c91b1e86477b58fff00006709da.pdf';
 const demarco='https://www.process.com.tr/upload/12661-Demarco-Outdoor-Aluminum-Architectural-Systems-September-2025.pdf#page=38';
 const windhager='https://www.windhager.eu/en/Products/ai_asset_download/213474#page=2';
 const rail=(code,name,shape,axis,allowance,qty=1)=>({code,name,shape,axis,allowance,qty});
 const manuals=[
  {id:'fenestra',kind:'screen',brand:'Fenestra',model:'ISPL18 · Plise kit',source:fenestra,
   reference:'Sistemin bitmiş dış eni ve boyu (FB × FH). Eylül 2022, s. 30 ve 127–128.',modes:['left','right'],
   parts:[rail('06210901','Üst kılavuz','guide','w',0),rail('06210902','Alt kılavuz','track','w',0),rail('06210201','Tutamak profili','grip','h',23),rail('06210301','Duvar profili','guide','h',23)]},
  {id:'windhager',kind:'screen',brand:'Windhager',model:'QA514-01 · EXPERT 100 × 120',source:windhager,
   reference:'Üretici B × H için net montaj açıklığını kullanır. İmalat föyü 03/2025, adım 3–6.',modes:['up'],
   parts:[rail('1','Yan kılavuz','guide','h',35,2),rail('2','Alt profil','track','w',40),rail('3','Kaset grubu (3, 3a, 3b)','cassette','w',0)]},
  {id:'process',kind:'screen',brand:'Process / Prosin',model:'Süper Seri Plise',source:'https://www.process.com.tr/upload/19412-Process-Allgemeiner-Produktkatalog-Feb-2026.pdf#page=77',
   reference:'Dış ölçü. Kesitler katalogdan, kesim ve tül payları kullandığınız montaj setinin imalat föyünden.',modes:['left','right'],
   parts:[rail('316','Yatay kasa','guide','w',null,2),rail('316','Dikey kasa','guide','h',null,2),rail('320','Kanat profili','grip','h',null)]},
  {id:'asistal',kind:'screen',brand:'Asistal',model:'Plise sineklik profilleri',source:'https://www.asistal.com/storage/profiles/media/2272/plise-sineklik-profilleri-2024-v1.pdf',
   reference:'Dış ölçü. Kesitler katalogdan, kesim ve tül payları montaj föyünden.',modes:['left','right','up','down','fixed'],
   parts:[rail('1940','Yatay kasa profili','track','w',null,2),rail('1941','Dikey kılavuz profili','guide','h',null,2)]},
  {id:'rollease',kind:'zip',brand:'Rollease Acmeda',model:'Zipscreen Box 120 · Ø78 · F56',source:rollease,
   reference:'Dış en W ve toplam düşey boy D. Kutu içi montaj / yan sabitleme. Ultra-Lock hariç, v4.4 s. 6. Boru, kumaş ve motor kapasitesini seçilen donanımın tablosundan doğrulayın.',modes:['up'],fabricWidth:82,fabricHeight:-250,
   parts:[rail('RE01-0101','120 mm kutu arka parça','corner','w',66),rail('RE01-0102','120 mm kutu ön kapak','cover','w',66),
    rail('SB04-0701','ZIP iç ray','track','h',143,2),rail('SB04-0702','U montaj rayı','guide','h',125,2),
    rail('RE01-0377','Ø78 sarım borusu','round','w',118),rail('RE15-0101','F56 alt ağırlık profili','grip','w',89)]},
  {id:'rollease190',kind:'zip',brand:'Rollease Acmeda',model:'Zipscreen Extreme Box 190 · Ø110 · Önden montaj',source:extreme+'#page=17',
   reference:'Nisan 2018 Box 190 önden montaj, s. 6.1. Boru, ray, etek ve kumaş eni tablodan gelir. Üst kutu ve kumaş boyu için donanım föyündeki toplam payı girin.',
   modes:['up'],fabricWidth:88,
   parts:[rail('RE01-0106','190 mm arka kutu','corner','w',null,2),rail('RE01-0107','190 mm ön kapak','cover','w',null),
    rail('SB04-0701','ZIP iç ray','track','h',203,2),rail('SB04-0702','U montaj rayı','guide','h',185,2),
    rail('SB04-0704','Önden sabitleme rayı','corner','h',191,2),rail('RB93-0110','Ø110 sarım borusu','round','w',130),
    rail('RE15-0111','F72 HD etek profili','grip','w',128)]},
  {id:'demarco',kind:'zip',brand:'Process / Demarco',model:'Düşey ZIP perde',source:demarco,
   reference:'Dış ölçü. Profil kodları üreticinin teknik kataloğundan. Kaset, ray ve kumaş payları kullanılan montaj tipine göre imalat föyünden girilir.',
   modes:['up'],
   parts:[rail('7150','Üst kasa profili','corner','w',null),rail('7151','Üst kasa kapağı','cover','w',null),
    rail('251','Yan kasa profili','guide','h',null,2),rail('252','Yan kasa kapağı','cover','h',null,2),
    rail('250','Hareketli etek profili','grip','w',null),rail('ZP 13','Sac tambur borusu','round','w',null)]},
  {id:'isotraZip',kind:'zip',brand:'ISOTRA',model:'SCREEN ZIP C 105 · Motorlu',source:'https://www.isotra.com/screen-zip',
   reference:'Bitmiş dış en ve kutu dahil boy. Üreticinin yayımladığı profil adları kullanılır. Montaja ait imalat paylarını girin.',
   modes:['up'],
   bounds:{minW:800,maxW:4500,minH:500,maxH:3000},parts:[rail('C 105','Üst kasa','cassette','w',null),
    rail('GS 40','Yan kılavuz','guide','h',null,2),rail('FZ 47','Alt profil','grip','w',null),rail('MR 024/1','Sarım borusu','round','w',null)]},
  {id:'ferrini',kind:'zip',brand:'Ferrini',model:'Zipline Neo · Düşey',source:ferrini,
   reference:'Dış ölçü. Ferrini kesim paylarını bayi portalında yayımlıyor. Kendi imalat föyünüzden kodları ve payları girin.',modes:['up'],
   parts:[rail('','110 mm kasa','cassette','w',null),rail('','43 × 43 mm yan kılavuz','guide','h',null,2),
    rail('','29 × 49 mm alt ağırlık','grip','w',null),rail('','Sarım borusu','round','w',null)]},
  {id:'customScreen',kind:'screen',brand:'Özel',model:'Sineklik',reference:'Dış ölçü. Kullandığınız sistemin profil kodlarını ve toplam paylarını girin.',
   modes:['left','right','up','down','fixed'],parts:[rail('','Yatay kasa','guide','w',null,2),rail('','Dikey kasa','guide','h',null,2),rail('','Kanat / tutamak','grip','h',null)]},
  {id:'temaZip',kind:'zip',brand:'Tema',model:'ZIP perde profilleri',
   source:'https://temaaluminyum.com.tr/wp-content/uploads/2022/03/Tema-Web.pdf#page=93',
   reference:'Dış kasa ölçüsü. Profil kodunu ve kesim payını seçtiğiniz Tema montaj setinin föyünden girin.',
   modes:['up'],parts:[rail('','Üst kasa','cassette','w',null),rail('','Yan kılavuz','track','h',null,2),
    rail('','Sarım borusu','round','w',null),rail('','Alt ağırlık','grip','w',null)]},
  {id:'customZip',kind:'zip',brand:'Özel',model:'ZIP perde',reference:'Dış ölçü. Kullandığınız sistemin profil kodlarını ve toplam paylarını girin.',
   modes:['up','down','left','right','fixed'],parts:[rail('','Kasa','cassette','w',null),rail('','Kılavuz ray','guide','h',null,2),rail('','Hareket profili','grip','w',null),rail('','Sarım borusu','round','w',null)]}
 ];
 const motionLabels={up:'Yukarı toplanır',down:'Aşağı toplanır',left:'Sola toplanır',right:'Sağa toplanır',fixed:'Sabit'};
 const screenFabrics=['Plise polyester','Fiberglas','Polen tülü','Kedi tülü'];
 const zipFabrics=['Screen %1','Screen %3','Screen %5','Screen %10','Blackout','Şeffaf PVC'];
 const shapes={
  guide:'M7 8H13V25H35V8H41V35H7Z M13 12H19V17H13 M29 17V12H35',
  track:'M5 29V13H10V25H38V13H43V34H5Z M10 17H16V22H10 M32 22V17H38',
  grip:'M7 8H41V17H30V25H37V37H11V25H18V17H7Z M20 27H28V32H20Z',
  cassette:'M8 8H40V38H8Z M13 13H35V33H13Z M8 31H20',
  corner:'M7 8H42V13H12V37H7Z M9 31H23V35H10',
  cover:'M40 8H35V33H8V38H40Z M35 10H28V14H35',
  round:'M24 7A17 17 0 1 1 24 41A17 17 0 1 1 24 7Z M24 12A12 12 0 1 1 24 36A12 12 0 1 1 24 12Z M17 9L19 14 M29 34L31 39'
 };
 const published120=manuals.find(item=>item.id==='rollease');
 const fixedVariants=[
  ['rollease160','Zipscreen Box 160 · Ø78 · F56',true,false],
  ['rollease120lock','Zipscreen Box 120 · Ø78 · Ultra-Lock V2',false,true],
  ['rollease160lock','Zipscreen Box 160 · Ø78 · Ultra-Lock V2',true,true]
 ];
 for(const [id,model,bigger,lock] of fixedVariants){
  const parts=published120.parts.map(part=>{
   if(bigger&&part.code==='RE01-0101')return {...part,code:'RE01-0111',name:'160 mm kutu arka parça'};
   if(bigger&&part.code==='RE01-0102')return {...part,code:'RE01-0113',name:'160 mm kutu ön kapak'};
   if(lock&&part.code==='SB04-0701')return {...part,allowance:210};
   return {...part};
  });
  manuals.push({...published120,id,model,parts,
   reference:'Yan / gömme montaj, Ø78 boru. Montaj kılavuzu v4.4 s. 6.'+
    (bigger?' Üreticinin Box 160 duyurusuna göre Ø78 donanım payları Box 120 ile aynı.':'')+
    (lock?' Ultra-Lock V2 için iç ray düşümü 67 mm artırılır.':' Ultra-Lock hariç.')});
 }
 const get=id=>manuals.find(item=>item.id===id);
 const complete=spec=>spec.kind!=='zip'||(spec.fabricWidth!=null&&spec.fabricHeight!=null&&spec.parts.every(part=>part.code&&part.allowance!=null));
 const hasAutomaticCuts=spec=>Boolean(spec&&complete(spec)&&spec.parts.every(part=>part.code&&part.allowance!=null));
 function verifiedCuts(layer){
  const spec=get(layer.catalog),w=Number(layer.width),h=Number(layer.height),qty=Number(layer.qty);
  if(!(w>0&&h>0&&qty>0))return [];
  return spec.parts.filter((part,i)=>part.code&&part.allowance!=null&&layer.parts?.[i]?.use!==false).map(part=>({
   ...part,length:round((part.axis==='w'?w:h)-part.allowance),qty:part.qty*qty,stock:layer.stock,color:layer.profileColor
  })).filter(part=>part.length>0);
 }
 const round=n=>Math.round((n+Number.EPSILON)*100)/100;
 function number(value,label,min,max,whole=false){
  const n=Number(value);
  if(value===''||value==null||!Number.isFinite(n)||n<min||n>max||(whole&&!Number.isInteger(n)))
   throw Error(label+' · '+min+' ile '+max+' arasında geçerli bir değer girin.');
  return n;
 }
 function calculate(layer){
  const spec=get(layer.catalog);
  if(!complete(spec))throw Error('Bu seri için üreticinin açık montaj föyünde tam kesim tablosu doğrulanamadı.');
  const width=number(layer.width,'En (mm)',100,10000),height=number(layer.height,'Boy (mm)',100,10000);
  const stock=number(layer.stock,'Profil stok boyu',100,50000);
  const qty=number(layer.qty,'Sistem adedi',1,99,true);
  let w=width,h=height,kit;
  if(spec.id==='fenestra'){
   kit=number(layer.kit,'Fenestra kit eni',1000,2200);
   w-=2*number(layer.side,'Yan braket adedi',0,2,true);
   h-=2*number(layer.top,'Üst/alt braket adedi',0,2,true);
   if(w>kit||h>2400)throw Error('Dış ölçü seçilen Fenestra kitine sığmıyor.');
  }
  if(spec.id==='windhager'){
   number(w,'Windhager net en',450,960);number(h,'Windhager net boy',450,1160);
  }
  if(spec.id==='ferrini'&&(w>7000||w*h>16000000))throw Error('Zipline Neo için katalog sınırı 7000 mm en ve 16 m².');
  if(spec.bounds){
   number(w,'Katalog dış eni',spec.bounds.minW,spec.bounds.maxW);
   number(h,'Katalog dış boyu',spec.bounds.minH,spec.bounds.maxH);
  }
  const partList=spec.parts.flatMap((part,index)=>{
   const selected=layer.parts?.[index]||{};
   if(selected.use===false)return [];
   const code=String(selected.code||part.code).trim();
   if(!code)throw Error(part.name+' için profil kodunu girin.');
   const pay=part.allowance??number(selected.allowance,part.name+' toplam payı',-500,2000);
   const length=round((part.axis==='w'?w:h)-pay);
   number(length,part.name+' kesim boyu',.1,stock);
   return [{code,name:part.name,length,qty:part.qty*qty,stock,shape:part.shape,color:layer.profileColor,
    source:spec.brand+' '+spec.model}];
  });
  const fenestraKit=spec.id==='fenestra';
  if(spec.id==='windhager')return {partList,fabric:{w:null,h:null,qty},
   note:'Hazır plise kaseti. Tutamak rayının iki ucundan '+round((970-w)/2)+' mm kısaltılır.'};
  const fabricW=fenestraKit?null:w-(spec.fabricWidth??number(layer.fabricW,'Tül/kumaş en payı',-1000,2000));
  const fabricH=fenestraKit?h-23:h-(spec.fabricHeight??number(layer.fabricH,'Tül/kumaş boy payı',-1000,2000));
  if(fabricW!=null)number(fabricW,'Tül/kumaş kesim eni',.1,12000);
  number(fabricH,'Tül/kumaş kesim boyu',.1,12000);
  return {partList,fabric:{w:fabricW==null?null:round(fabricW),h:round(fabricH),qty},
   note:fenestraKit?'Hazır pile paketi. Ray ilk kesim B1 '+round(w+(kit-w)/2)+' mm; son kesim B2 '+round(w)+' mm.':spec.reference};
 }
 function geometry(layer,d,open,stack){
  const w=Number(layer.width)/1000,h=Number(layer.height)/1000,x=Number(layer.x)/1000,y=Number(layer.y)/1000;
  if(!(w>0&&w<=10&&h>0&&h<=10&&Number.isFinite(x)&&Number.isFinite(y)))return [];
  const offset=(Number(layer.z)||0)/1000;
  const t=Math.min(layer.kind==='zip'?.045:.025,w/10,h/10);
  const rearGap=.035+Math.max(0,offset)+stack*.065;
  const rear=d.interior?-rearGap-t*1.4:d.d+rearGap;
  const z=layer.kind==='zip'&&!d.accessoryOnly?rear:offset-.055-stack*.065;
  const result=[];
  const add=(X,Y,Z,a,c,e,cloth=false)=>{
   if(a>0&&c>0)result.push({x:X,y:Y,z:Z,a,c,e,material:0,
    color:cloth?layer.fabricColor:layer.profileColor,cloth,layer:layer.id});
  };
  add(x,y,z,t,h,t);add(x+w-t,y,z,t,h,t);
  add(x,y,z,w,t,t);add(x,y+h-t,z,w,t,t);
  const remaining=1-Math.min(1,Math.max(0,open||0))*.97;
  const vertical=layer.direction==='up'||layer.direction==='down';
  const width=(w-t*2)*(vertical||layer.direction==='fixed'?1:remaining);
  const height=(h-t*2)*(!vertical||layer.direction==='fixed'?1:remaining);
  const lx=layer.direction==='right'?x+w-t-width:x+t;
  const ly=layer.direction==='up'?y+h-t-height:y+t;
  add(lx,ly,z+t*.3,width,height,t*.3,true);
  if(vertical){
   add(x+t,layer.direction==='up'?ly:ly+height-t,z,width,t,t);
   add(x,layer.direction==='up'?y+h-t*1.8:y,z,w,t*1.8,t*1.4);
  }else if(layer.direction!=='fixed')add(layer.direction==='left'?lx+width-t:lx,ly,z,t,height,t);
  return result;
 }
 function projection(points){
  const [a,b,c,d]=points;
  const cross=(p,q,r)=>(q[0]-p[0])*(r[1]-q[1])-(q[1]-p[1])*(r[0]-q[0]);
  if(points.some((p,i)=>cross(p,points[(i+1)%4],points[(i+2)%4])<=1e-5))
   throw Error('Köşeleri sırayla seçin: sol üst, sağ üst, sağ alt, sol alt.');
  const sx=a[0]-b[0]+c[0]-d[0],sy=a[1]-b[1]+c[1]-d[1];
  const x1=b[0]-c[0],x2=d[0]-c[0],y1=b[1]-c[1],y2=d[1]-c[1],det=x1*y2-x2*y1;
  const g=(sx*y2-x2*sy)/det,h=(x1*sy-sx*y1)/det;
  if(!Number.isFinite(g)||!Number.isFinite(h)||1+g<=0||1+h<=0||1+g+h<=0)
   throw Error('Seçilen montaj köşeleri geçersiz.');
  return (u,v)=>{
   const den=1+g*u+h*v;
   return [(a[0]+(b[0]*(1+g)-a[0])*u+(d[0]*(1+h)-a[0])*v)/den,
    (a[1]+(b[1]*(1+g)-a[1])*u+(d[1]*(1+h)-a[1])*v)/den];
  };
 }
 let photoGpu;
 function inverseProjection(points){
  const at=projection(points),a=at(0,0),b=at(1,0),c=at(1,1),d=at(0,1);
  const sx=a[0]-b[0]+c[0]-d[0],sy=a[1]-b[1]+c[1]-d[1];
  const x1=b[0]-c[0],x2=d[0]-c[0],y1=b[1]-c[1],y2=d[1]-c[1],det=x1*y2-x2*y1;
  const G=(sx*y2-x2*sy)/det,H=(x1*sy-sx*y1)/det;
  const A=b[0]*(1+G)-a[0],B=d[0]*(1+H)-a[0],C=a[0],D=b[1]*(1+G)-a[1],E=d[1]*(1+H)-a[1],F=a[1];
  return [[E-F*H,C*H-B,B*F-C*E],[F*G-D,A-C*G,C*D-A*F],[D*H-E*G,B*G-A*H,A*E-B*D]];
 }
 function newPhotoGpu(){
  if(typeof document==='undefined')return null;
  const canvas=document.createElement('canvas'),gl=canvas.getContext('webgl',{alpha:true,premultipliedAlpha:false,preserveDrawingBuffer:true});
  if(!gl||!gl.createShader)return null;
  const compile=(kind,code)=>{
   const shader=gl.createShader(kind);gl.shaderSource(shader,code);gl.compileShader(shader);
   if(!gl.getShaderParameter(shader,gl.COMPILE_STATUS))throw Error('Projection shader');
   return shader;
  };
  const vertex=compile(gl.VERTEX_SHADER,'attribute vec2 vertex; varying vec2 pixel; void main(){ gl_Position=vec4(vertex,0.0,1.0); pixel=vec2((vertex.x+1.0)*.5,(1.0-vertex.y)*.5); }');
  const fragment=compile(gl.FRAGMENT_SHADER,'precision highp float; varying vec2 pixel; uniform vec3 a,b,c; uniform sampler2D model; void main(){ vec3 p=vec3(pixel,1.0); vec2 uv=vec2(dot(a,p),dot(b,p))/dot(c,p); if(uv.x<0.0||uv.x>1.0||uv.y<0.0||uv.y>1.0) discard; gl_FragColor=texture2D(model,uv); }');
  const program=gl.createProgram();gl.attachShader(program,vertex);gl.attachShader(program,fragment);gl.linkProgram(program);
  if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error('Projection program');
  gl.useProgram(program);
  const buffer=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,buffer);
  gl.bufferData(gl.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),gl.STATIC_DRAW);
  const vertexLocation=gl.getAttribLocation(program,'vertex');
  gl.enableVertexAttribArray(vertexLocation);gl.vertexAttribPointer(vertexLocation,2,gl.FLOAT,false,0,0);
  const texture=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,texture);
  gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
  return {canvas,gl,uniforms:['a','b','c'].map(key=>gl.getUniformLocation(program,key))};
 }
 function photoGpuWarp(ctx,source,points){
  try{
   if(photoGpu===undefined)photoGpu=newPhotoGpu();
   if(!photoGpu||photoGpu.gl.isContextLost())return false;
   const {canvas,gl,uniforms}=photoGpu,w=ctx.canvas.width,h=ctx.canvas.height;
   const matrix=inverseProjection(points.map(([x,y])=>[x/w,y/h]));
   if(canvas.width!==w)canvas.width=w;
   if(canvas.height!==h)canvas.height=h;
   gl.viewport(0,0,w,h);gl.clearColor(0,0,0,0);gl.clear(gl.COLOR_BUFFER_BIT);
   matrix.forEach((row,i)=>gl.uniform3fv(uniforms[i],row));
   gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,source);
   gl.drawArrays(gl.TRIANGLE_STRIP,0,4);
   ctx.drawImage(canvas,0,0);
   return true;
  }catch(error){photoGpu=null;return false;}
 }
 function warp(ctx,source,points){
  const at=projection(points);
  if(photoGpuWarp(ctx,source,points))return;
  const n=10,stepX=source.width/n,stepY=source.height/n;
  function triangle(x,y,a,b,c,upper){
   ctx.save();ctx.beginPath();ctx.moveTo(...a);ctx.lineTo(...b);ctx.lineTo(...c);ctx.closePath();ctx.clip();
   const A=(b[0]-a[0])/stepX,B=(b[1]-a[1])/stepX,C=(c[0]-a[0])/stepY,D=(c[1]-a[1])/stepY;
   if(upper)ctx.transform(A,B,C,D,a[0]-A*x-C*y,a[1]-B*x-D*y);
   else ctx.transform(-A,-B,-C,-D,a[0]+A*(x+stepX)+C*(y+stepY),a[1]+B*(x+stepX)+D*(y+stepY));
   ctx.drawImage(source,0,0);ctx.restore();
  }
  const grid=Array.from({length:n+1},(_,j)=>Array.from({length:n+1},(_,i)=>at(i/n,j/n)));
  for(let j=0;j<n;j++)for(let i=0;i<n;i++){
   triangle(i*stepX,j*stepY,grid[j][i],grid[j][i+1],grid[j+1][i],true);
   triangle(i*stepX,j*stepY,grid[j+1][i+1],grid[j+1][i],grid[j][i+1],false);
  }
 }
 const currencies=['TRY','EUR','USD'];
 function totals(lines,rate,included){
  const sub=lines.reduce((sum,item)=>sum+item.qty*item.price,0);
  const vat=included?sub-Math.round(sub*10000/(10000+rate)):Math.round(sub*rate/10000);
  return {net:included?sub-vat:sub,vat,total:included?sub:sub+vat};
 }
 return {manuals,get,hasAutomaticCuts,motionLabels,screenFabrics,zipFabrics,shapes,calculate,complete,verifiedCuts,geometry,projection,inverseProjection,warp,currencies,totals};
})();
