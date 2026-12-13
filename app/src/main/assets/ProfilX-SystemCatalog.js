/* Public manufacturer references. Cutting rules require a matching, verified assembly. */
const ProfilXSystemCatalog = (() => {
 const asistal='https://asistal.com/tr/tum-kataloglar';
 const albert='https://www.albertgenau.com/tr/cambalkon-dwg-dosyasi-mi-ariyorsunuz';
 const sistem='https://www.sistemal.com/wp-content/uploads/2025/08/glass_balcony_cam_balkon-gilloutine_web-katalog-2022-revize.pdf';
 const giyotinyum='https://giyotinyum.com.tr/index.php/en/catalogs';
 const isotra='https://www.isotra.com/d-doc/2/3131/639063993774666667/sesit_Site_proti_hmyzu_EN_11_2_2026.pdf';
 const akpa='https://akpaas.com.tr/aluminyum-profil/';
 const ab100='https://asistal.com/storage/products/media/2454/ab100-m-2025-v1.pdf';
 const tema='https://temaaluminyum.com.tr/wp-content/uploads/2022/03/Tema-Web.pdf';
 const temaCatalogues='https://temaaluminyum.com.tr/kataloglar/';
 const asa='https://www.rescara.com.tr/medya/bilgi-merkezi/kataloglar/';
 const asaSystems='https://www.rescara.com.tr/sites/1/upload/files/ASAS_Mimariurunkatalogu24-336.pdf';
 const temaSlide='https://temaaluminyum.com.tr/wp-content/uploads/2016/10/cam-balkon-sistemleri-katalogu.pdf#page=11';
 const entries=[
  ['tema-folding','folding','Tema','Tek camlı katlanır balkon',tema+'#page=28','park',{panels:4}],
  ['tema-folding-igu','folding','Tema','T.2151 · Isıcamlı katlanır balkon',tema+'#page=39','park',
   {panels:4,glassUnit:'insulated',profile:{depth:.046,sill:.0638,bottom:.0427,top:.0427},codes:['T.2151','T.2152','T.2153']}],
  ['tema-slide-flat','sliding','Tema','Tek cam · Eşiksiz sürme',temaSlide,'stack',
   {panels:5,codes:['T688','T686','T684','T685']}],
  ['tema-slide-threshold','sliding','Tema','Tek cam · Eşikli sürme',temaSlide,'stack',
   {panels:5,codes:['T688','T687','T684','T685']}],
  ['tema-slide-igu','sliding','Tema','Isıcamlı sürme balkon','https://temaaluminyum.com.tr/sistemler/mimari-sistemler/tema-isicamli-surme-cam-balkon-sistemi/','stack',{panels:4,glassUnit:'insulated'}],
  ['tema-lift-single','guillotine','Tema','Tek camlı giyotin',tema+'#page=71','lift',{panels:3}],
  ['tema-lift-igu','guillotine','Tema','Isıcamlı giyotin',tema+'#page=76','lift',{panels:3,glassUnit:'insulated'}],
  ['tema-lift-manual','guillotine','Tema','Manuel giyotin',tema+'#page=88','lift',{panels:2}],
  ['tema-canvas','pergola','Tema','Kumaş pergola',temaCatalogues,'canvas',{panels:8}],
  ['tema-glass-roof','glassRoof','Tema','Kış bahçesi · Sabit cam tavan',tema+'#page=95','fixed',{panels:4}],
  ['tema-wind','wind','Tema','Otomatik rüzgâr kırıcı',temaCatalogues,'liftWind',{panels:2,height:1700}],
  ['tema-screen','screenFixed','Tema','Sabit sineklik profilleri',tema+'#page=145','fixed',{panels:1}],
  ['asas-folding-rfg46','folding','ASAŞ / Rescara','RFG46',asa,'park',{panels:4}],
  ['asas-rst83','thermal','ASAŞ / Rescara','RST83 · Yalıtımlı sürme','https://www.rescara.com.tr/Sites/1/upload/files/04_RST83_KATALOG-434.pdf','stack',
   {panels:2,glassUnit:'insulated',profile:{depth:.0834,tracks:2,rollers:true}}],
  ['asas-rst58','thermal','ASAŞ / Rescara','RST58 · Yalıtımlı sürme',asaSystems+'#page=15','stack',{panels:2,glassUnit:'insulated'}],
  ['asas-rst102plus','thermal','ASAŞ / Rescara','RST102 Plus · Yalıtımlı sürme',asa,'stack',{panels:2,glassUnit:'insulated'}],
  ['asas-rst162','thermal','ASAŞ / Rescara','RST162 · Yalıtımlı sürme',asa,'stack',{panels:2,glassUnit:'insulated'}],
  ['asas-rwt75f','thermal','ASAŞ / Rescara','RWT75F · Yalıtımlı doğrama',asa,'hinge',{panels:2,glassUnit:'insulated'}],
  ['asas-rwt95','thermal','ASAŞ / Rescara','RWT95 · Yalıtımlı doğrama',asa,'hinge',{panels:2,glassUnit:'insulated'}],
  ['asas-sky65','glassRoof','ASAŞ / Rescara','SKY65 · Işıklık',asa,'fixed',{panels:4}],
  ['akpa-icb40','folding','AKPA','ICB40','https://akpaas.com.tr/wp-content/uploads/2020/08/Is%D0%9Dcaml%D0%9D-Cam-Balkon.pdf','park',{panels:3,glassUnit:'insulated'}],
  ['albert-tiara','folding','Albert Genau','Tiara',albert,'park',{panels:6}],
  ['sistem-fold','folding','Sistem Alüminyum','Isıcamlı cam balkon',sistem+'#page=26','park',{glassUnit:'insulated',panels:5}],
  ['asistal-ab100-flat','sliding','Asistal','AB100 · Eşiksiz 8 mm · 3 kanat sağa',ab100+'#page=7','stack',{panels:3,cut:'flat3',right:true}],
  ['asistal-ab100-step','sliding','Asistal','AB100 · Eşikli 8 mm · 5 kanat sağa',ab100+'#page=14','stack',{panels:5,cut:'step5',right:true}],
  ['asistal-ab100-flat-left','sliding','Asistal','AB100 · Eşiksiz 8 mm · 3 kanat sola',ab100+'#page=8','stack',{panels:3,cut:'flat3',left:true}],
  ['asistal-ab100-step-left','sliding','Asistal','AB100 · Eşikli 8 mm · 5 kanat sola',ab100+'#page=15','stack',{panels:5,cut:'step5',left:true}],
  ['asistal-ab100-flat-center','sliding','Asistal','AB100 · Eşiksiz 8 mm · 6 kanat iki yana',ab100+'#page=9','stack',{panels:6,cut:'flat6',split:true}],
  ['asistal-ab100-step-center','sliding','Asistal','AB100 · Eşikli 8 mm · 10 kanat iki yana',ab100+'#page=16','stack',{panels:10,cut:'step10',split:true}],
  ['asistal-ab101','sliding','Asistal','AB101','https://asistal.com/storage/products/media/2461/ab101-2025-v1.pdf','stack',{panels:3}],
  ['asistal-ab160','sliding','Asistal','AB160','https://asistal.com/sistemler/teknik-katalog/asistal-ab160-teknik-katalog.pdf','stack',{panels:3}],
  ['akpa-scb10','sliding','AKPA','SCB10',akpa,'stack',{panels:3,legacy:true}],
  ['akpa-scb100','sliding','AKPA','SCB100','https://akpaas.com.tr/wp-content/uploads/2022/06/SCB10-SURME-CAM-BALKON-SISTEMI.pdf#page=17','stack',{panels:3}],
  ['akpa-iscb140','sliding','AKPA','ISCB140','https://akpaas.com.tr/iscb140-isicamli-surme-cam-balkon-sistemi/','stack',{panels:4,glassUnit:'insulated'}],
  ['albert-slide08','sliding','Albert Genau','SlideMaster 08','https://www.albertgenau.com/upload/Node/27104/files/Esikli_Surme_Cambalkon_pdf.pdf','stack',{panels:4}],
  ['albert-slide-twin','sliding','Albert Genau','SlideMaster Twin',albert,'stack',{panels:4,glassUnit:'insulated'}],
  ['akpa-sh110','guillotine','AKPA','SH110','https://akpaas.com.tr/sh110-motorlu-giyotin-sistem/','lift',{panels:3}],
  ['sistem-guillotine','guillotine','Sistem Alüminyum','Giyotin · 15451 kasa',sistem+'#page=45','lift',{panels:3}],
  ['albert-vertimono','guillotine','Albert Genau','Vertiflex Mono',albert,'lift',{panels:3}],
  ['giyotinyum-classic','guillotine','Giyotinyum','Giyotin',giyotinyum,'lift',{panels:3}],
  ['corradi-palladia','pergola','Corradi','Pergotenda Palladia','https://www.corradi.eu/en/products/pergotenda','canvas',{panels:8}],
  ['giyotinyum-pergola','pergola','Giyotinyum','Kumaş pergole',giyotinyum,'canvas',{panels:8}],
  ['isotra-artosi','bio','ISOTRA','ARTOSI','https://www.isotra.com/artosi-bioclimatic-pergola','louvre',{panels:12,angle:130}],
  ['rennu-piston','bio','RENNU','Piston',giyotinyum,'louvre',{panels:12}],
  ['rennu-rolling','bio','RENNU','Makas · Rolling Roof',giyotinyum,'retractLouvre',{panels:12}],
  ['aluprof-roof','glassRoof','Aluprof','MB-SR50N EI','https://oprimfocul.aluprof.com/download/MB-SR50N_EI_EN.pdf','fixed',{panels:4}],
  ['wind-up-down','wind','Windbreak Systems','UP & DOWN Plus','https://www.windbreaksystems.com/Content/Images/uploaded/Manuals/up-down-plus_en.pdf','liftWind',{panels:2,height:1700}],
  ['asistal-al45','aldox','Asistal','AL45 Aldoks',asistal,'hinge',{panels:2}],
  ['akpa-aldoks','aldox','AKPA','Aldoks',akpa,'hinge',{panels:2}],
  ['asistal-c60','c60','Asistal','C60 Vitrin',asistal,'hinge',{panels:2}],
  ['winsa-dorado','pvc','Winsa','Dorado 76','https://www.winsa.com.tr/files/ca608d45-1481-43e4-9e13-af34435c69dcpdf_12-08-2020_12-50-32.pdf','hinge',{panels:2,glassUnit:'insulated'}],
  ['egepen-legend-slide','pvc','Egepen Deceuninck','Legend Sürme Plus','https://www.egepen.com.tr/sistem-posterleri-36','stack',{panels:2,glassUnit:'insulated'}],
  ['asistal-th68','thermal','Asistal','TH 68',asistal,'hinge',{panels:2,glassUnit:'insulated'}],
  ['asistal-th78','thermal','Asistal','TH 78',asistal,'hinge',{panels:2,glassUnit:'insulated'}],
  ['asistal-ls60','thermal','Asistal','LS 60',asistal,'stack',{panels:2,glassUnit:'insulated'}],
  ['isotra-c1','screenFixed','ISOTRA','C1',isotra+'#page=5','fixed',{panels:1}],
  ['fenestra-slide','screenSlide','Fenestra','Sürme çerçeve','https://fenestra.si/wp-content/uploads/2024/11/Repromaterial-Komarniki-2022-EN.pdf#page=118','stack',{panels:2}],
  ['isotra-h1','screenHinged','ISOTRA','H1',isotra,'hinge',{panels:1}],
  ['isotra-ps1','screenPleated','ISOTRA','PS1 / PS1 V','https://www.isotra.com/d-doc/2/2252/638757369934700000/sesit_Site_proti_hmyzu_EN_2_9_2024.pdf#page=51','pleat',{panels:1}],
  ['isotra-g10','screenRoll','ISOTRA','G10',isotra,'roll',{panels:1}],
  ['alucobond-tray','composite','3A Composites','ALUCOBOND Kaset','https://www.alucobond.com/files/downloads/produkte/en/ALUCOBOND_processing_EN.pdf#page=18','fixed',{panels:4}]
 ].map(([id,system,brand,series,source,mechanism,settings])=>({id:'catalog:'+id,system,brand,series,source,mechanism,...settings}));
 const indexed=new Map(entries.map(entry=>[entry.id,entry]));
 const get=(id,system)=>{const item=indexed.get(id);return item?.system===system?item:null;};
 const model=project=>project?get(project.catalogId,project.system):null;
 const name=entry=>entry.brand+' · '+entry.series;
 const choices=system=>entries.filter(item=>item.system===system&&!item.legacy).map(item=>({
  value:item.id,series:name(item),name:name(item)+(item.cut?' · Otomatik kesim':' · Teknik katalog')
 }));
 function cutMotion(entry,index){
  if(index===0&&(entry.left||entry.split)||index===entry.panels-1&&(entry.right||entry.split))return 'fixed';
  return entry.left||entry.split&&index<entry.panels/2?'slideL':'slideR';
 }
 const defaults=entry=>{
  if(!entry)return {};
  const result={catalogId:entry.id,panels:entry.panels};
  if(entry.glassUnit)result.glassUnit=entry.glassUnit;
  if(entry.height)result.height=entry.height;
  if(entry.cut)result.panelSetup=Object.fromEntries(Array.from({length:entry.panels},
   (_,i)=>[i+1,{motion:cutMotion(entry,i)}]));
  if(entry.mechanism==='retractLouvre')result.panelSetup=Object.fromEntries(Array.from({length:entry.panels},(_,i)=>[i+1,{motion:'retract'}]));
  return result;
 };
 const mechanisms={
  folding:'İlk cam içeri döner. Diğer camlar sırayla rayda park noktasına gelir ve tek tek içeri katlanır. Gölgeli zemin balkonun iç tarafını gösterir.',
  sliding:'Öndeki kanat hareket eder, yanındaki kanadı yakalar ve kanatlar ayrı raylarda aynı park noktasında üst üste gelir.',
  guillotine:'İlk hareketli cam dikey kılavuzunda ilerler. Diğer hareketli camı yakalayarak sabit cam hizasında toplar.',
  vertiflexTwin:'İki hareketli cam bağlantılı olarak aşağı iner ve sabit alt camın arkasında toplanır.',
  tam:'Camlar önce aşağıda toplanır. Ardından temizlik düğmesiyle içeri yatırılabilir.',
  pergola:'Motorlu taşıyıcılar geriye ilerler. Ara profiller birbirine yaklaşırken kumaş kıvrılarak toplanır.',
  bio:'Lameller eksenleri üzerinde birlikte dönerek geçişi ve ışığı ayarlar.',
  glassRoof:'Cam tavan sabit taşıyıcılar üzerinde durur.',
  wind:'Korkuluk camları sabit durur.',
  aldox:'Kanat, seçilen sol veya sağ menteşenin düşey ekseninde döner.',
  c60:'Kapı veya pencere kanadı menteşe ekseninde döner.',
  pvc:'Menteşeli kanat yana açılır. Vasistas seçildiğinde alt eksenden içeri yatar.',
  thermal:'Menteşeli kanat yana açılır. Vasistas seçildiğinde alt eksenden içeri yatar.',
  screenFixed:'Sineklik kasası pencere açıklığında sabit durur.',
  screenSlide:'Sineklik çerçevesi alt ve üst ray boyunca yana kayar.',
  screenHinged:'Tül ve çerçeve, menteşenin düşey ekseninde birlikte döner.',
  screenPleated:'Tül kıvrımları yan kasaya doğru sıkışırken hareketli dikme rayda kayar.',
  screenRoll:'Tül üst kasete sarılır. Alt çekme profili tülle birlikte yükselir.',
  composite:'Cephe kasetleri taşıyıcı üzerinde sabit durur.',
  zip:'Kumaş kasete sarılır. Alt profil yan ZIP kılavuzları arasında hareket eder.'
 };
 function description(project){
  const entry=model(project);
  if(entry?.mechanism==='liftWind')return 'Üst rüzgâr camı düşey kılavuzda yükselir. Alt cam sabit kalır.';
  if(entry?.mechanism==='retractLouvre')return 'Lameller dönerken bağlantılı taşıyıcılar arka tarafa doğru bir araya gelir.';
  if(entry?.mechanism==='stack'&&['pvc','thermal'].includes(project.system))return mechanisms.sliding;
  return mechanisms[project.system]||'';
 }
 function previewProfile(project){
  const entry=model(project);
  if(entry?.profile)return entry.profile;
  if(entry?.cut&&entry.system==='sliding'){
   const flat=entry.cut.startsWith('flat');
   return {depth:.10,sill:flat?.014:.040,bottom:.094,top:.0164,rollers:true,tracks:entry.split?entry.panels/2:entry.panels};
  }
  if(entry?.id==='catalog:asistal-ab101')return {depth:.101,bottom:.069,tracks:4,rollers:true};
  if(entry?.id==='catalog:akpa-iscb140')return {depth:.140,tracks:4,rollers:true};
  if(project?.system==='folding'){
   if(/\bCB40\b/i.test(project.series||''))return {depth:.040,sill:.060,bottom:.044,top:.044};
   if(/\bAB40T\b/i.test(project.series||''))return {depth:.04,sill:.0593,bottom:.053,top:.053};
   if(/\bAB40\b/i.test(project.series||''))return {depth:.04,sill:.0623,bottom:.042,top:.042};
   if(/\bRFG46\b/i.test(project.series||''))return {depth:.04594,sill:.05862,bottom:.0384,top:.0384};
  }
  return null;
 }
 function cutCodes(entry){
  if(!entry?.cut)return [];
  const flat=entry.cut.startsWith('flat');
  return [flat?'AB100-301':'AB100-3457',flat?'AB100-302':'AB100-3458','AB100-3460','AB100-3464','AB100-3463'];
 }
 function hasCutStock(project,entry=model(project)){
  return Boolean(entry?.cut&&(project.catalogStock||Object.values(project.catalogStockByCode||{}).some(Boolean)));
 }
 function calculate(project,panels,glassOnly=false,forReport=false){
  const entry=model(project);
  if(!entry?.cut)throw Error('Bu seri için üretici föyündeki kesimleri elle girin.');
  const n=entry.panels,flat=entry.cut.startsWith('flat');
  const w=Number(project.width),h=Number(project.height);
  if(panels.length!==n||panels.some((panel,i)=>panel.motion!==cutMotion(entry,i))||
     project.glassUnit!=='single'||project.frames?.length||project.drawingName)
   throw Error('Katalog hesabı 8 mm tek cam, '+n+' kanat ve seçili kasa ile açılım düzeninde kullanılabilir.');
  const gw=(w-60)/n+(entry.split?(flat?11.5:12):20),gh=h-(flat?135:139.3);
  if(!Number.isFinite(gw)||!Number.isFinite(gh)||gw<=0||gh<=0||gw>1800||h>2500||gw*gh>4000000)
   throw Error('Ölçüler 8 mm dış mekân katalog hesabının sınırları dışında.');
  const glass={name:'Kanat camı · 8 mm tek cam',width:gw,height:gh,qty:n,unit:'single',combo:'8 mm',blind:'no'};
  if(glassOnly)return glass;
  const [frame,lower,lowerSash,upperSash,edge]=cutCodes(entry);
  const rows=[
   [frame,'Yan kasa',h-(flat?7.6:28),2],
   [frame,'Üst kasa',w-(flat?0:106),1],
   [lower,'Alt kasa',w-(flat?0:106),1],
   [lowerSash,'Alt kanat profili',gw,n],
   [upperSash,'Üst kanat profili',gw,n],
   [edge,'Kanat birleşim profili',h-(flat&&!entry.left?160:164),n-(entry.split?2:1)]
  ];
  const parts=rows.map(([code,partName,length,qty])=>{
   const stock=Number(project.catalogStockByCode?.[code]||project.catalogStock);
   const validStock=Number.isFinite(stock)&&stock>0&&stock<=50000;
   if(!validStock&&!forReport)throw Error(code+' için geçerli stok boyu girin.');
   if(length<=0)throw Error(code+' için pozitif kesim ölçüsü bulunamadı.');
   if(!forReport&&length+Number(project.kerf)>stock)throw Error(code+' kesimi ve testere payı stok boyuna sığmalı.');
   return {code,name:partName,length,qty,stock:validStock?stock:null,color:project.color,source:name(entry)};
  });
  return {parts,glass};
 }
 return {get,model,name,choices,defaults,description,calculate,previewProfile,cutCodes,hasCutStock};
})();
