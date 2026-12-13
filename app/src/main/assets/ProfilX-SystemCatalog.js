/* Public manufacturer references. Cutting rules require a matching, verified assembly. */
const ProfilXSystemCatalog = (() => {
 const asistal='https://asistal.com/tr/tum-kataloglar';
 const albert='https://www.albertgenau.com/tr/cambalkon-dwg-dosyasi-mi-ariyorsunuz';
 const sistem='https://www.sistemal.com/wp-content/uploads/2025/08/glass_balcony_cam_balkon-gilloutine_web-katalog-2022-revize.pdf';
 const giyotinyum='https://giyotinyum.com.tr/index.php/en/catalogs';
 const isotra='https://www.isotra.com/d-doc/2/3131/639063993774666667/sesit_Site_proti_hmyzu_EN_11_2_2026.pdf';
 const akpa='https://akpaas.com.tr/aluminyum-profil/';
 const ab100='https://asistal.com/storage/products/media/2454/ab100-m-2025-v1.pdf';
 const entries=[
  ['albert-tiara','folding','Albert Genau','Tiara',albert,'park',{panels:6}],
  ['sistem-fold','folding','Sistem Alüminyum','Isıcamlı cam balkon',sistem+'#page=26','park',{glassUnit:'insulated',panels:5}],
  ['asistal-ab100-flat','sliding','Asistal','AB100 · Eşiksiz 8 mm · 3 kanat sağa',ab100+'#page=8','stack',{panels:3,cut:'flat3',right:true}],
  ['asistal-ab100-step','sliding','Asistal','AB100 · Eşikli 8 mm · 5 kanat sağa',ab100+'#page=14','stack',{panels:5,cut:'step5',right:true}],
  ['asistal-ab101','sliding','Asistal','AB101','https://asistal.com/storage/products/media/2461/ab101-2025-v1.pdf','stack',{panels:3}],
  ['asistal-ab160','sliding','Asistal','AB160','https://asistal.com/sistemler/teknik-katalog/asistal-ab160-teknik-katalog.pdf','stack',{panels:3}],
  ['akpa-scb10','sliding','AKPA','SCB10','https://akpaas.com.tr/wp-content/uploads/2022/06/SCB10-SURME-CAM-BALKON-SISTEMI.pdf#page=17','stack',{panels:3}],
  ['akpa-scb100','sliding','AKPA','SCB100','https://akpaas.com.tr/scb100-surme-cam-balkon-sistemi/','stack',{panels:3}],
  ['albert-slide08','sliding','Albert Genau','SlideMaster 08','https://www.albertgenau.com/upload/Node/27104/files/Esikli_Surme_Cambalkon_pdf.pdf','stack',{panels:4}],
  ['albert-slide-twin','sliding','Albert Genau','SlideMaster Twin',albert,'stack',{panels:4,glassUnit:'insulated'}],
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
 const choices=system=>entries.filter(item=>item.system===system).map(item=>({
  value:item.id,series:name(item),name:name(item)+(item.cut?' · Otomatik kesim':' · Teknik katalog')
 }));
 const defaults=entry=>{
  if(!entry)return {};
  const result={catalogId:entry.id,panels:entry.panels};
  if(entry.glassUnit)result.glassUnit=entry.glassUnit;
  if(entry.height)result.height=entry.height;
  if(entry.right)result.panelSetup=Object.fromEntries(Array.from({length:entry.panels},
   (_,i)=>[i+1,{motion:i===entry.panels-1?'fixed':'slideR'}]));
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
 function calculate(project,panels){
  const entry=model(project);
  if(!entry?.cut)throw Error('Bu seri için üretici föyündeki kesimleri elle girin.');
  const n=entry.panels, flat=entry.cut==='flat3';
  const w=Number(project.width),h=Number(project.height),stock=Number(project.catalogStock);
  if(panels.length!==n||panels.some((panel,i)=>panel.motion!==(i===n-1?'fixed':'slideR'))||
     project.glassUnit!=='single'||project.frames?.length||project.drawingName)
   throw Error('Katalog hesabı 8 mm tek camlı, tek dikdörtgen kasada ve sağa toplanan '+n+' kanatta kullanılabilir.');
  const gw=(w-60)/n+20,gh=h-(flat?135:139.3);
  if(!Number.isFinite(gw)||!Number.isFinite(gh)||gw<=0||gh<=0||gw>1800||h>2500||gw*gh>4000000)
   throw Error('Ölçüler 8 mm dış mekân katalog hesabının sınırları dışında.');
  if(!Number.isFinite(stock)||stock<=0||stock>50000)throw Error('Bu profiller için ortak stok boyunu girin.');
  const frame=flat?'AB100-301':'AB100-3457';
  const rows=[
   [frame,'Yan kasa',h-(flat?7.6:28),2],
   [frame,'Üst kasa',w-(flat?0:106),1],
   [flat?'AB100-302':'AB100-3458','Alt kasa',w-(flat?0:106),1],
   ['AB100-3460','Alt kanat profili',gw,n],
   ['AB100-3464','Üst kanat profili',gw,n],
   ['AB100-3463','Kanat birleşim profili',h-(flat?160:164),n-1]
  ];
  if(rows.some(([, ,length])=>length<=0||length+Number(project.kerf)>stock))
   throw Error('Profil boylarını ve testere payını kontrol edin. Her kesim stok boyuna sığmalı.');
  return {
   parts:rows.map(([code,name,length,qty])=>({code,name,length,qty,stock,color:project.color,source:entry.brand+' '+entry.series})),
   glass:{name:'Kanat camı · 8 mm tek cam',width:gw,height:gh,qty:n,unit:'single',combo:'8 mm',blind:'no'}
  };
 }
 return {get,model,name,choices,defaults,description,calculate};
})();
