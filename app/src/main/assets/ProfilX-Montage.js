/* Layout and animation geometry for the project workspace. Dimensions are in metres. */
const ProfilXMontage = (() => {
 const labels={
  fixed:'Sabit', slideL:'Sola sürülür', slideR:'Sağa sürülür', swingL:'Sol menteşe', swingR:'Sağ menteşe',
  foldL:'Sola katlanır', foldR:'Sağa katlanır', up:'Yukarı toplanır', down:'Aşağı toplanır',
  tilt:'Döner lamel', retract:'Derinlikte toplanır', vent:'Vasistas'
 };
 const roofs=new Set(['pergola','glassRoof','bio']);
 const screens=new Set(['screenFixed','screenSlide','screenHinged','screenPleated','screenRoll']);
 // Visual proportions for the preview, independent of the manufacturing cut data.
 const sections={
  aldox:{jamb:.046,sash:.036,depth:.070,tracks:1,step:.23,handle:'lever'},
  c60:{jamb:.060,sash:.044,depth:.086,tracks:1,step:.37,handle:'lever'},
  pvc:{jamb:.073,sash:.059,depth:.105,tracks:1,step:.20,handle:'lever',round:true},
  thermal:{jamb:.067,sash:.050,depth:.099,tracks:1,step:.34,handle:'lever',thermal:true},
  folding:{jamb:.033,sash:.018,depth:.081,tracks:1,step:.10,handle:'grip'},
  sliding:{jamb:.036,sash:.026,depth:.105,tracks:3,step:.20,handle:'pull'},
  guillotine:{jamb:.052,sash:.035,depth:.110,tracks:3,step:.23},
  wind:{jamb:.038,sash:.023,depth:.062,tracks:1,step:.11},
  screenFixed:{jamb:.022,sash:.016,depth:.029,tracks:1,step:.18},
  screenSlide:{jamb:.026,sash:.021,depth:.046,tracks:2,step:.16,handle:'pull'},
  screenHinged:{jamb:.028,sash:.022,depth:.040,tracks:1,step:.21,handle:'grip'},
  screenPleated:{jamb:.024,sash:.018,depth:.037,tracks:1,step:.20},
  screenRoll:{jamb:.028,sash:.021,depth:.046,tracks:1,step:.18},
  composite:{jamb:.027,sash:.010,depth:.059,tracks:0,step:.08}
 };
 const previewDepth=(system,project)=>ProfilXSystemCatalog.previewProfile(project)?.depth||sections[system]?.depth||.09;
 const linkedGiyotin=system=>system==='vertiflexTwin'||system==='tam';
 function options(system,project){
  const mechanism=ProfilXSystemCatalog.model(project)?.mechanism;
  if(system==='wind'&&mechanism==='liftWind')return ['fixed','up'];
  if(['glassRoof','wind','composite','screenFixed'].includes(system))return ['fixed'];
  if(system==='screenHinged')return ['fixed','swingL','swingR'];
  if(system==='bio')return ['fixed',...(mechanism==='louvre'?['tilt']:mechanism==='retractLouvre'?['retract']:['tilt','retract'])];
  if(system==='pergola')return ['fixed','retract'];
  if(linkedGiyotin(system))return ['fixed','down'];
  if(['guillotine','screenRoll'].includes(system))return ['fixed','up','down'];
  if(['folding','screenPleated'].includes(system))return ['fixed','foldL','foldR','slideL','slideR'];
  if(['sliding','screenSlide'].includes(system))return ['fixed','slideL','slideR'];
  if(mechanism==='stack')return ['fixed','slideL','slideR'];
  if(ProfilXSystemCatalog.model(project)?.thermal)return ['swingL','swingR','vent'];
  if(['pvc','thermal'].includes(system))return ['fixed','swingL','swingR','vent','slideL','slideR'];
  return ['fixed','swingL','swingR','slideL','slideR'];
 }
 function glaze(system){return !screens.has(system)&&!['pergola','bio','composite'].includes(system);}
 const handledSystems=new Set(['folding','sliding','aldox','c60','pvc','thermal','screenSlide','screenHinged']);
 const hasHandle=system=>handledSystems.has(system);
 const handleLabels={auto:'Seri varsayılanı',none:'Kolsuz',left:'Sol kenar',right:'Sağ kenar'};
 const validHandle=value=>Object.hasOwn(handleLabels,value)?value:'auto';
 function handles(project,list){
  const folds=project.system==='folding'?foldingSteps(list):new Map();
  const series=ProfilXSystemCatalog.model(project);
  return new Map(list.map(panel=>{
   let side=panel.handle;
   if(!hasHandle(project.system))side='none';
   if(side==='auto'){
    const fold=folds.get(panel.id);
    const follower=series?.cut&&series.system==='sliding'&&list.some(other=>other.row===panel.row&&other.motion===panel.motion&&
     (panel.motion==='slideL'?other.col>panel.col:panel.motion==='slideR'&&other.col<panel.col));
    side=fold?.rank>0||follower||panel.motion==='fixed'&&list.length>1?'none'
     :['swingR','slideR','foldR'].includes(panel.motion)?'left':'right';
   }
   return [panel.id,side];
  }));
 }
 function supportsBlind(project){
  return project.glassUnit==='insulated'&&glaze(project.system)&&project.system!=='glassRoof'&&!linkedGiyotin(project.system);
 }
 function panels(project,d){
  const system=project.system, modes=options(system,project);
  const model=ProfilXSystemCatalog.model(project);
  const vertical=['guillotine','tam','screenRoll','vertiflexTwin'].includes(system);
  const roof=roofs.has(system);
  const rows=roof?1:vertical?d.n:d.rows;
  const columns=roof?d.n:vertical?1:d.n;
  const result=[];
  for(let row=0;row<rows;row++)for(let col=0;col<columns;col++){
   const id=row*columns+col+1, saved=project.panelSetup?.[id];
   const twinFollower=linkedGiyotin(system)&&row>0;
   const motion=twinFollower?(row===1?result[0].motion:'fixed'):
    modes.includes(saved?.motion)?saved.motion:defaultMotion(system,row,col,rows,columns,model);
   result.push({id,row,col,rows,columns,motion,handle:validHandle(saved?.handle),blind:supportsBlind(project)&&Boolean(saved?.blind),
    label:roof?'Panel '+id:'Panel '+id+' · '+(row+1)+'. sıra, '+(col+1)+'. sütun'});
  }
  return result;
 }
 function defaultMotion(system,row,col,rows,columns,model){
  if(linkedGiyotin(system))return row===rows-1?'fixed':'down';
  if(system==='wind'&&model?.mechanism==='liftWind')return 'up';
  if(system==='guillotine')return row===rows-1?'fixed':'down';
  if(system==='screenRoll')return 'up';
  if(system==='folding'||system==='screenPleated')return 'foldL';
  if(system==='sliding'||system==='screenSlide'||model?.mechanism==='stack')return col===0&&columns>1?'fixed':'slideL';
  if(system==='bio')return model?.mechanism==='retractLouvre'?'retract':'tilt';
  if(system==='pergola')return 'retract';
  if(system==='screenHinged')return 'swingL';
  return options(system).includes('swingL')&&(columns===1||col>0)?'swingL':'fixed';
 }
 function foldingSteps(list){
  const groups=new Map();
  for(const panel of list){
   if(panel.motion!=='foldL'&&panel.motion!=='foldR')continue;
   const key=panel.row*2+Number(panel.motion==='foldR');
   if(!groups.has(key))groups.set(key,[]);
   groups.get(key).push(panel);
  }
  const ordered=[...groups].sort(([a],[b])=>a-b).flatMap(([side,group])=>
   group.sort((a,b)=>side%2?b.col-a.col:a.col-b.col).map((panel,rank)=>({panel,rank})));
  const total=ordered.length;
  return new Map(ordered.map(({panel,rank},i)=>[panel.id,{rank,start:i/total,end:(i+1)/total}]));
 }
 function foldingProgress(amount,step){
  return clamp01((amount-step.start)/(step.end-step.start));
 }
 function foldingPhase(amount,step){
  const local=foldingProgress(amount,step);
  return !local?'':local>=1?'Parkta':!step.rank||local>=.60?'Dönme noktasında':'Rayda ilerliyor';
 }
 function driverRanks(list){
  const ranks=new Map();
  for(const panel of list){
   let rank=0,key;
   if(panel.motion==='slideL'||panel.motion==='slideR'){
    rank=panel.motion==='slideL'?panel.col:panel.columns-1-panel.col;
    key=panel.row+'-'+panel.motion;
   }else if(panel.motion==='up'||panel.motion==='down'){
    rank=panel.motion==='down'?panel.rows-1-panel.row:panel.row;
    key=panel.col+'-'+panel.motion;
   }else continue;
   ranks.set(key,Math.max(rank,ranks.get(key)||0));
  }
  return ranks;
 }
 function catalogueSlide(model,list,frame,width,jamb){
  if(!model?.cut||model.system!=='sliding'||list.length!==model.panels||list[0].rows!==1)return null;
  if(list.some(panel=>panel.motion!==ProfilXSystemCatalog.cutMotion(model,panel.col)))return null;
  const count=list.length,clear=width-2*jamb;
  const overlap=Math.min(model.split?.014:.020,clear/(count*4));
  const sashWidth=(clear+(count-1)*overlap)/count,pitch=sashWidth-overlap;
  const travelPerSash=pitch-Math.min(.008,pitch/10);
  const lastRank=(model.split?count/2:count)-1;
  const groupProgress=new Map(['slideL','slideR'].map(motion=>[
   motion,Math.max(0,...list.filter(panel=>panel.motion===motion).map(panel=>progress(panel,frame)))
  ]));
  return new Map(list.map(panel=>{
   const x=jamb+panel.col*pitch;
   const left=panel.motion==='slideL'||(panel.motion==='fixed'&&panel.col===0);
   const rank=left?panel.col:count-1-panel.col;
   const travel=rank*travelPerSash;
   const pickup=(lastRank-rank)*travelPerSash;
   const driven=lastRank*travelPerSash*(groupProgress.get(panel.motion)||0);
   const dx=(left?-1:1)*Math.max(0,Math.min(travel,driven-pickup));
   return [panel.id,{x,width:sashWidth,track:rank,move:dx?{dx}:null}];
  }));
 }
 function geometry(project,d,frame={}){
  if(linkedGiyotin(project.system))return ProfilXVertiflexTwin.geometry(d,panels(project,d),frame,project.system==='tam');
  const {w,h,d:depth,b}=d, system=project.system;
  const roof=roofs.has(system), glass=glaze(system), screen=screens.has(system);
  const model=ProfilXSystemCatalog.model(project), sizing=ProfilXSystemCatalog.previewProfile(project);
  const railSashes=model?.cut&&system==='sliding';
  const section=sections[system],t=Math.min(railSashes?.030:section?.jamb||.065,w/12,h/12,roof?depth/3:Infinity),result=[];
  const list=panels(project,d);
  const slide=catalogueSlide(model,list,frame,w,t);
  const folds=system==='folding'?foldingSteps(list):new Map();
  const drivers=driverRanks(list), hardwareSides=handles(project,list);
  const profile=sizing&&(sizing.sill||sizing.bottom||sizing.rollers)?sizing:null;
  const add=(x,y,z,a,c,e,material=0,motion=null,panel=null,finishKey=null,color=null)=>{
   if(a>0&&c>0&&e>0)result.push({x,y,z,a,c,e,material,motion,panel,finishKey,color});
  };
  if(roof){
   for(let i=0;i<=b;i++){
    const x=Math.min(w-t,w*i/b);
    add(x,0,0,t,h,t);add(x,0,depth-t,t,h,t);add(x,h-t,0,t,t,depth);
   }
   add(0,h-t,0,w,t,t,0,null,null,'frame');add(0,h-t,depth-t,w,t,t,0,null,null,'frame');
   const step=(depth-2*t)/list.length;
   const fabricOpen=system==='pergola'?Math.max(0,...list.map(panel=>progress(panel,frame))):0;
   const fabricPitch=Math.min(step,.047);
   const fabricLead=t+(step-fabricPitch)*list.length*fabricOpen;
   const carrier=index=>Math.max(t+index*step,fabricLead+index*fabricPitch);
   for(const panel of list){
    const z=t+panel.col*step, open=progress(panel,frame);
    if(system==='pergola'){
     const front=carrier(panel.col),back=carrier(panel.col+1),pitch=back-front;
     const sag=Math.min(.22,Math.sqrt(Math.max(0,step*step-pitch*pitch))*.40);
     add(t,h-t*.57,back-.014,w-2*t,t*.20,.028,0,null,panel.id,'frame');
     for(let j=0;j<8;j++){
      const from=j/8,to=(j+1)/8;
      const y1=h-t*.43-Math.sin(from*Math.PI)*sag,y2=h-t*.43-Math.sin(to*Math.PI)*sag;
      const x1=t,x2=w-t,z1=front+from*pitch,z2=front+to*pitch;
      const surface=[[x1,y1,z1],[x2,y1,z1],[x2,y2,z2],[x1,y2,z2]];
      const mesh=surface.concat(surface.map(([x,y,z])=>[x,y-.004,z]));
      result.push({mesh,material:0,panel:panel.id,color:'#c9bbaa'});
     }
     continue;
    }
    const angle=(model?.angle||90)*Math.PI/180;
    const retract=panel.motion==='retract'?soft(clamp01((open-.24)/.76)):0;
    const pitch=step+(Math.min(step,.042)-step)*retract;
    const parked=depth-t-step/2-(list.length-1-panel.col)*pitch;
    const move=panel.motion==='tilt'?{xAngle:-angle*open,pivotY:h-t*.6,pivotZ:z+step/2}
     :panel.motion==='retract'?{xAngle:-Math.PI*.49*soft(clamp01(open/.30)),pivotY:h-t*.6,pivotZ:z+step/2,dz:parked-z-step/2}:null;
    add(t,h-t*.6,z,w-2*t,t*.27,Math.max(step*.88,step-.008),glass?1:0,move,panel.id);
   }
  }else{
   const vertical=system==='guillotine';
   const usesHorizontalRails=list.some(panel=>panel.motion==='slideL'||panel.motion==='slideR');
   const tracks=vertical?list[0].rows:usesHorizontalRails?profile?.tracks??list[0].columns:section?.tracks??1;
   const trackPosition=index=>depth*(.14+(.72*(index+.5))/Math.max(1,tracks));
   const sill=Math.min(h*.17,profile?.sill??t*.58);
   add(0,0,0,w,sill,depth,0,null,null,'frame');
   add(0,h-t*.58,0,w,t*.58,depth,0,null,null,'frame');
   if(profile){
    const rib=Math.min(depth*.13,.008);
    add(t,sill,0,w-2*t,rib,rib,0,null,null,'frame');
    add(t,sill,depth-rib,w-2*t,rib,rib,0,null,null,'frame');
    add(t,h-t*.74,depth*.10,w-2*t,rib,depth*.80,0,null,null,'seal','#273237');
   }
   for(let i=0;i<tracks;i++){
    const z=trackPosition(i),rail=Math.min(.012,depth*.35/Math.max(1,tracks));
    if(vertical){
     for(const x of [t,t+w-2*t])add(x-rail/2,t,z-rail/2,rail,h-2*t,rail,0,null,null,'frame');
    }else{
     add(t,sill,z-rail/2,w-2*t,Math.min(t*.28,.012),rail,0,null,null,'frame');
     add(t,h-t,z-rail/2,w-2*t,t*.42,rail,0,null,null,'frame');
    }
   }
   for(const x of [0,w-t]){
    add(x,0,0,t,h,depth,0,null,null,'frame');
    add(x+(x===0?t:-t*.18),t*.57,depth*.16,t*.18,h-t*1.14,depth*.47,0,null,null,'frame');
    if(section?.thermal)add(x+t*.1,t*.65,depth*.43,t*.8,h-t*1.3,depth*.14,0,null,null,'seal','#253036');
   }
   for(const panel of list){
    const slidingPart=slide?.get(panel.id);
    const stepX=slidingPart?.width??(w-2*t)/panel.columns,stepY=(h-2*t)/panel.rows;
    const x=slidingPart?.x??t+panel.col*stepX, lift=profile?Math.max(0,sill-t):0;
    const y=t+lift+(panel.rows-panel.row-1)*stepY, paneH=stepY-lift;
    const edge=Math.min(section?.sash||t*.53,stepX*.2,paneH*.2);
    const open=progress(panel,frame), blind=Math.max(0,Math.min(1,frame.blind?.[panel.id]??1));
    const fold=folds.get(panel.id);
    const thickness=fold?Math.min(depth*.32,project.glassUnit==='insulated'?.023:.017):depth*(tracks>1?.52/tracks:.42);
    const track=slidingPart?.track??(vertical?panel.row:profile?.tracks&&panel.columns>tracks&&panel.col>=tracks?panel.columns-1-panel.col:panel.col);
    const z=tracks>1||fold?trackPosition(track%Math.max(1,tracks))-thickness/2:depth*.30;
    const move=slidingPart?slidingPart.move:transform(panel,open,x,y,w,h,stepX,stepY,t,z+thickness/2,system,fold,drivers,Boolean(model?.thermal));
    if(fold){
     const left=panel.motion==='foldL', hinge=left?x+edge*.16:x+stepX-edge*.48;
     const runner=Math.min(.026,stepX*.14), runnerDepth=Math.min(.022,depth*.31);
     for(const yy of [y-edge*.31,y+paneH-edge*.37]){
      add(hinge,yy,z-(runnerDepth-thickness)/2,edge*.37,edge*.67,runnerDepth,0,move,panel.id,'hinge','#63787f');
      add(left?x+stepX-runner:x,yy,z-(runnerDepth-thickness)/2,runner,edge*.42,runnerDepth,0,move,panel.id,'runner','#81949b');
     }
    }
    if(system==='screenPleated'){
     const right=panel.motion==='foldR'||panel.motion==='slideR';
     const span=stepX+(Math.min(stepX,edge*2.2)-stepX)*open;
     const left=right?x+stepX-span:x;
     const folds=Math.min(36,Math.max(6,Math.round(stepX/.045)));
     const pitch=span/folds, pleat=Math.min(thickness*.44,pitch*.8);
     for(let i=0;i<folds;i++){
      const x1=left+i*pitch,x2=x1+pitch,front=z+(i%2)*pleat,back=z+((i+1)%2)*pleat;
      const surface=[[x1,y+edge,front],[x2,y+edge,back],[x2,y+stepY-edge,back],[x1,y+stepY-edge,front]];
      result.push({mesh:surface.concat(surface.map(([x,y,z])=>[x,y,z+.001])),material:3,panel:panel.id});
     }
     add(right?left:left+span-edge,y,z,edge,stepY,thickness,0,null,panel.id,'handle');
     continue;
    }
    if(system==='screenRoll'){
     const visible=(stepY-edge)*(1-open), downward=panel.motion==='down';
     const top=downward?y+visible:y+stepY;
     add(x,downward?y:y+stepY-edge,z,stepX,edge,thickness*1.5,0,null,panel.id,'frame');
     add(x,top-visible,z,stepX,visible,thickness*.28,3,null,panel.id);
     add(x,downward?top-Math.min(edge,visible):top-visible,z,stepX,Math.min(edge,visible),thickness,0,null,panel.id,'handle');
     continue;
    }
    if(system==='wind'&&model?.mechanism==='liftWind'){
     const ph=stepY*.52;
     add(x+edge,y+edge,z,stepX-2*edge,ph-edge,thickness*.54,1,null,panel.id);
     const raised=y+edge+open*(stepY-ph);
     add(x+edge,raised,z+thickness*.64,stepX-2*edge,ph-edge,thickness*.46,1,null,panel.id);
     add(x+edge,raised+ph-edge,z+thickness*.64,stepX-2*edge,edge*.45,thickness*.56,0,null,panel.id,'frame');
     continue;
    }
    if(system==='composite'){
     const gap=Math.min(.004,stepX*.06,stepY*.06);
     add(x+gap,y+gap,z,stepX-2*gap,stepY-2*gap,thickness*.58,0,move,panel.id,null,project.claddingColor||project.color);
     continue;
    }
    const bottom=Math.min(paneH*.22,profile?.bottom??edge);
    const top=Math.min(paneH*.18,profile?.top??edge);
    const railWidth=profile?Math.min(edge,.012):edge;
    add(x,y,z,stepX,bottom,thickness,0,move,panel.id);
    add(x,y+paneH-top,z,stepX,top,thickness,0,move,panel.id);
    for(const xx of [x,x+stepX-railWidth])add(xx,y+bottom,z,railWidth,paneH-top-bottom,thickness,0,move,panel.id);
    const glassHeight=paneH-top-bottom, glassWidth=stepX-2*railWidth;
    if(glass&&project.glassUnit==='insulated'){
     for(const plane of [.19,.70])add(x+railWidth,y+bottom,z+thickness*plane,glassWidth,glassHeight,thickness*.12,1,move,panel.id);
     for(const yy of [y+bottom,y+paneH-top-.006])add(x+railWidth,yy,z+thickness*.27,glassWidth,.006,thickness*.45,0,move,panel.id,'seal','#63717a');
    }else add(x+railWidth,y+bottom,z+thickness*.25,glassWidth,glassHeight,thickness*.45,glass?1:screen?3:0,move,panel.id);
    if(profile?.rollers){
     const block=Math.min(.025,stepX*.12);
     for(const offset of [.12,.88]){
      const center=x+stepX*offset;
      add(center-block/2,y-.004,z+thickness*.09,block,.014,thickness*.8,0,move,panel.id,'runner','#758b97');
      if(slidingPart&&panel.motion!=='fixed')
       add(center-block*.26,y-.011,z+thickness*.26,block*.52,.013,thickness*.48,0,move,panel.id,'runner','#28333b');
     }
    }
    if(section?.step&&!profile){
     const lip=edge*section.step,front=z-thickness*.19;
     for(const yy of [y,y+stepY-lip])add(x,yy,front,stepX,lip,thickness*.22,0,move,panel.id,'frame');
     for(const xx of [x,x+stepX-lip])add(xx,y+lip,front,lip,stepY-2*lip,thickness*.22,0,move,panel.id,'frame');
    }
    if(glass&&!profile){
     const gasket=Math.min(.006,edge*.28),front=z-gasket*.24;
     for(const yy of [y+edge-gasket,y+stepY-edge]){
      add(x+edge-gasket,yy,front,stepX-2*(edge-gasket),gasket,thickness*.52,0,move,panel.id,'seal','#252d30');
     }
     for(const xx of [x+edge-gasket,x+stepX-edge]){
      add(xx,y+edge,front,gasket,stepY-2*edge,thickness*.52,0,move,panel.id,'seal','#252d30');
     }
    }
    const side=hardwareSides.get(panel.id);
    if(side!=='none'){
     const lever=section?.handle==='lever',pull=section?.handle==='pull';
     const handleHeight=Math.min(lever?.110:pull?.145:.205,stepY*.38),plateWidth=Math.min(.041,edge*1.55);
     const hx=side==='left'?x:x+stepX-plateWidth;
     const hy=y+(paneH-handleHeight)*.48, projection=Math.min(.039,stepX*.18);
     const hardware=(xx,yy,zz,a,c,e,color)=>add(xx,yy,zz,a,c,e,0,move,panel.id,'handle',color);
     hardware(hx,hy,z-.008,plateWidth,handleHeight,.009,'#333c40');
     if(lever){
      const length=Math.min(.128,stepX*.35), arm=hx+(hx===x?0:plateWidth-length);
      hardware(hx+plateWidth*.2,hy+handleHeight*.43,z-projection,plateWidth*.62,.025,projection,'#606c72');
      hardware(arm,hy+handleHeight*.43,z-projection-.012,length,.025,.018,section.round?'#dde4e6':'#a2aeb3');
     }else{
      for(const off of [.12,.73])hardware(hx+plateWidth*.22,hy+handleHeight*off,z-projection,plateWidth*.56,handleHeight*.15,projection,'#606c72');
      hardware(hx+plateWidth*.19,hy+handleHeight*.09,z-projection-.009,plateWidth*.62,handleHeight*.81,.012,'#a2aeb3');
     }
    }
    if(panel.blind){
     const visibleHeight=stepY-2*edge;
     const count=Math.max(3,Math.min(18,Math.floor(180/list.length),Math.ceil(visibleHeight/.052)));
     const step=visibleHeight/count, slats=Math.round(count*blind);
     const tilt=frame.tilt?.[panel.id]??0;
     for(let i=0;i<slats;i++){
      const yy=y+stepY-edge-(i+1)*step;
      add(x+edge,yy,z+thickness*.8,stepX-2*edge,Math.max(.004,step*(.32+.38*tilt)),thickness*.21,2,move);
     }
    }
   }
  }
  return result;
 }
 function progress(panel,frame) {
  return panel.motion==='fixed'?0:Math.max(0,Math.min(1,frame.open?.[panel.id]??0));
 }
 const clamp01=value=>Math.min(1,Math.max(0,value));
 const soft=value=>value*value*(3-2*value);
 function coupledTravel(amount,rank,driver){
  return rank?clamp01((driver*amount-(driver-rank))/rank):0;
 }
 function transform(p,amount,x,y,w,h,a,c,t,z,system,fold,drivers,inward){
  if(!amount)return null;
  const left=t,right=w-t-a,high=h-t-c,low=t;
  const toRight=p.motion.endsWith('R');
  const rank=toRight?p.columns-p.col-1:p.col;
  switch(p.motion){
   case 'slideL':
   case 'slideR': {
    const open=coupledTravel(amount,rank,drivers.get(p.row+'-'+p.motion));
    return {dx:((toRight?right:left)-x)*open};
   }
   case 'foldL':
   case 'foldR': {
    if(!fold)return null;
    const open=foldingProgress(amount,fold);
    if(!open)return null;
    const stack=Math.min(.034,a/Math.max(2,p.columns));
    const target=toRight?right-fold.rank*stack:left+fold.rank*stack;
    const travel=fold.rank?soft(clamp01(open/.59)):1;
    const pivot=soft(clamp01(fold.rank?(open-.60)/.40:open/.94));
    return {dx:(target-x)*travel,yAngle:(toRight?-1:1)*Math.PI*.497*pivot,
     pivotX:toRight?x+a:x,pivotZ:z};
   }
   case 'swingL': return {yAngle:(inward?1:-1)*Math.PI*.48*amount,pivotX:x,pivotZ:z};
   case 'swingR': return {yAngle:(inward?-1:1)*Math.PI*.48*amount,pivotX:x+a,pivotZ:z};
   case 'vent': return {xAngle:-.29*amount,pivotY:y,pivotZ:z};
   case 'up':
   case 'down': {
    const rankY=p.motion==='up'?p.row:p.rows-1-p.row;
    const open=system==='guillotine'?coupledTravel(amount,rankY,drivers.get(p.col+'-'+p.motion)):amount;
    return {dy:((p.motion==='up'?high:low)-y)*open};
   }
   default: return null;
  }
 }
 function vertices(box){
  const points=box.mesh||[[0,0,0],[1,0,0],[1,1,0],[0,1,0],[0,0,1],[1,0,1],[1,1,1],[0,1,1]]
   .map(([x,y,z])=>[box.x+x*box.a,box.y+y*box.c,box.z+z*box.e]);
  const move=box.motion;
  if(!move)return points;
  return points.map(([X,Y,Z])=>{
    if(move.zAngle){
     const ox=X-move.pivotX,oy=Y-move.localPivotY,c=Math.cos(move.zAngle),s=Math.sin(move.zAngle);
     X=move.pivotX+ox*c-oy*s;Y=move.localPivotY+ox*s+oy*c;
    }
    if(move.yAngle){
     const ox=X-move.pivotX,oz=Z-move.pivotZ,c=Math.cos(move.yAngle),s=Math.sin(move.yAngle);
     X=move.pivotX+ox*c+oz*s;Z=move.pivotZ-ox*s+oz*c;
    }
    if(move.xAngle){
     const oy=Y-move.pivotY,oz=Z-move.pivotZ,c=Math.cos(move.xAngle),s=Math.sin(move.xAngle);
     Y=move.pivotY+oy*c-oz*s;Z=move.pivotZ+oy*s+oz*c;
    }
    X+=move.dx||0;Y+=move.dy||0;Z+=move.dz||0;
   return [X,Y,Z];
  });
 }
 function motionSequence(items, preferred){
  const byId=new Map(items.map(item=>[item.key,item]));
  const sorted=[];
  for(const key of preferred){
   if(!byId.has(key))continue;
   sorted.push(byId.get(key));byId.delete(key);
  }
  return sorted.concat([...byId.values()]);
 }
 function sequenceProgress(t,index,count){
  const clamp=value=>Math.min(1,Math.max(0,value));
  const ease=value=>value*value*(3-2*value);
  const part=.4/count;
  const opening=clamp((t-.035-index*part)/part);
  const closing=clamp((t-.565-(count-1-index)*part)/part);
  return ease(opening)*(1-ease(closing));
 }
 function profileGeometry(item){
  const {axis,shape,color,id}=item;
  const origin=[item.x/1000,item.y/1000,item.z/1000];
  const length=item.length/1000,w=item.width/1000,h=item.height/1000;
  const t=Math.min(w,h)*.19;
  const wall=(u,v,uu,vv)=>{
   const offsets=axis==='horizontal'?[0,u,v]:axis==='depth'?[u,v,0]:[u,0,v];
   const sizes=axis==='horizontal'?[length,uu,vv]:axis==='depth'?[uu,vv,length]:[uu,length,vv];
   const [x,y,z]=origin.map((value,i)=>value+offsets[i]);
   return {x,y,z,a:sizes[0],c:sizes[1],e:sizes[2],color,material:0,profile:id};
  };
  if(shape==='solid')return [wall(0,0,w,h)];
  const base=wall(0,0,w,t),left=wall(0,t,t,h-t);
  if(shape==='angle')return [base,left];
  const right=wall(w-t,t,t,h-t);
  if(shape==='channel')return [base,left,right];
  return [base,wall(0,h-t,w,t),wall(0,t,t,h-2*t),wall(w-t,t,t,h-2*t)];
 }
 return {labels,options,glaze,hasHandle,supportsBlind,panels,geometry,vertices,motionSequence,sequenceProgress,profileGeometry,linkedGiyotin,previewDepth,
  foldingSteps,foldingProgress,foldingPhase,handleLabels,handles};
})();

