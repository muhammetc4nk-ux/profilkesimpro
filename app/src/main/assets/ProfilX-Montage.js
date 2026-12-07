/* Layout and animation geometry for the project workspace. Dimensions are in metres. */
const ProfilXMontage = (() => {
 const labels={
  fixed:'Sabit', slideL:'Sola sürülür', slideR:'Sağa sürülür', swingL:'Sol menteşe', swingR:'Sağ menteşe',
  foldL:'Sola katlanır', foldR:'Sağa katlanır', up:'Yukarı toplanır', down:'Aşağı toplanır',
  tilt:'Döner lamel', retract:'Derinlikte toplanır'
 };
 const roofs=new Set(['pergola','glassRoof','bio']);
 const screens=new Set(['screenFixed','screenSlide','screenHinged','screenPleated','screenRoll']);
 const linkedGiyotin=system=>system==='vertiflexTwin'||system==='tam';
 function options(system){
  if(['glassRoof','wind','composite','screenFixed'].includes(system))return ['fixed'];
  if(system==='bio')return ['fixed','tilt','retract'];
  if(system==='pergola')return ['fixed','retract'];
  if(linkedGiyotin(system))return ['fixed','down'];
  if(['guillotine','screenRoll'].includes(system))return ['fixed','up','down'];
  if(['folding','screenPleated'].includes(system))return ['fixed','foldL','foldR','slideL','slideR'];
  if(['sliding','screenSlide'].includes(system))return ['fixed','slideL','slideR'];
  return ['fixed','swingL','swingR','slideL','slideR'];
 }
 function glaze(system){return !screens.has(system)&&!['pergola','bio','composite'].includes(system);}
 const handledSystems=new Set(['folding','sliding','aldox','c60','pvc','thermal','screenSlide','screenHinged']);
 const hasHandle=system=>handledSystems.has(system);
 function supportsBlind(project){
  return project.glassUnit==='insulated'&&glaze(project.system)&&project.system!=='glassRoof'&&!linkedGiyotin(project.system);
 }
 function panels(project,d){
  const system=project.system, modes=options(system);
  const vertical=['guillotine','tam','screenRoll','vertiflexTwin'].includes(system);
  const roof=roofs.has(system);
  const rows=roof?1:vertical?d.n:d.rows;
  const columns=roof?d.n:vertical?1:d.n;
  const result=[];
  for(let row=0;row<rows;row++)for(let col=0;col<columns;col++){
   const id=row*columns+col+1, saved=project.panelSetup?.[id];
   const twinFollower=linkedGiyotin(system)&&row>0;
   const motion=twinFollower?(row===1?result[0].motion:'fixed'):
    modes.includes(saved?.motion)?saved.motion:defaultMotion(system,row,col,rows);
   result.push({id,row,col,rows,columns,motion,blind:supportsBlind(project)&&Boolean(saved?.blind),
    label:roof?'Panel '+id:'Panel '+id+' · '+(row+1)+'. sıra, '+(col+1)+'. sütun'});
  }
  return result;
 }
 function defaultMotion(system,row,col,rows){
  if(linkedGiyotin(system))return row===rows-1?'fixed':'down';
  if(system==='guillotine')return row===rows-1?'fixed':'up';
  if(system==='screenRoll')return 'up';
  if(system==='folding'||system==='screenPleated')return 'foldL';
  if(system==='sliding'||system==='screenSlide')return col===0?'fixed':'slideL';
  if(system==='bio')return 'tilt';
  if(system==='pergola')return 'retract';
  if(system==='screenHinged')return 'swingL';
  return options(system).includes('swingL')&&col>0?'swingL':'fixed';
 }
 function geometry(project,d,frame={}){
  if(linkedGiyotin(project.system))return ProfilXVertiflexTwin.geometry(d,panels(project,d),frame,project.system==='tam');
  const {w,h,d:depth,b}=d, system=project.system;
  const roof=roofs.has(system), glass=glaze(system), screen=screens.has(system);
  const t=Math.min(.065,w/12,h/12,depth/3), result=[];
  const list=panels(project,d);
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
   for(const panel of list){
    const z=t+panel.col*step, open=progress(panel,frame);
    const move=panel.motion==='tilt'?{xAngle:-1.23*open,pivotY:h,pivotZ:z+step/2}
     :panel.motion==='retract'?{dz:(depth-t-step-z)*open,dy:(panel.col%3)*t*.22*open}:null;
    add(t,h-t*.6,z,w-2*t,t*.27,Math.max(step*.88,step-.008),glass?1:0,move,panel.id);
   }
  }else{
   for(const y of [0,h-t*.51])add(0,y,0,w,t*.51,depth,0,null,null,'frame');
   for(const z of [0,depth*.45,depth*.88]){
    add(0,t*.51,z,w,t*.49,depth*.12,0,null,null,'frame');
    add(0,h-t,z,w,t*.49,depth*.12,0,null,null,'frame');
   }
   add(0,0,0,t,h,depth,0,null,null,'frame');
   add(w-t,0,0,t,h,depth,0,null,null,'frame');
   for(const panel of list){
    const stepX=(w-2*t)/panel.columns,stepY=(h-2*t)/panel.rows;
    const x=t+panel.col*stepX,y=t+(panel.rows-panel.row-1)*stepY;
    const edge=Math.min(t*.53,stepX*.2,stepY*.2);
    const open=progress(panel,frame), blind=Math.max(0,Math.min(1,frame.blind?.[panel.id]??1));
    const move=transform(panel,open,x,y,w,h,stepX,stepY,t,depth);
    const z=depth*.38, thickness=depth*.25;
    add(x,y,z,stepX,edge,thickness,0,move);
    add(x,y+stepY-edge,z,stepX,edge,thickness,0,move);
    add(x,y,z,edge,stepY,thickness,0,move);
    add(x+stepX-edge,y,z,edge,stepY,thickness,0,move);
    add(x+edge,y+edge,z+thickness*.25,stepX-2*edge,stepY-2*edge,thickness*.45,glass?1:screen?3:0,move,panel.id);
    if(glass){
     const gasket=Math.min(.006,edge*.28),front=z-gasket*.24;
     for(const yy of [y+edge-gasket,y+stepY-edge]){
      add(x+edge-gasket,yy,front,stepX-2*(edge-gasket),gasket,thickness*.52,0,move,panel.id,'seal','#252d30');
     }
     for(const xx of [x+edge-gasket,x+stepX-edge]){
      add(xx,y+edge,front,gasket,stepY-2*edge,thickness*.52,0,move,panel.id,'seal','#252d30');
     }
    }
    if(hasHandle(system)&&(panel.motion!=='fixed'||list.length===1)){
     const handleHeight=Math.min(.165,stepY*.34),plateWidth=Math.min(.038,edge*1.55);
     const hx=['swingR','slideR','foldR'].includes(panel.motion)?x:x+stepX-plateWidth;
     const hy=y+(stepY-handleHeight)*.48, projection=Math.min(.039,stepX*.18);
     const hardware=(xx,yy,zz,a,c,e,color)=>add(xx,yy,zz,a,c,e,0,move,panel.id,'handle',color);
     hardware(hx,hy,z-.008,plateWidth,handleHeight,.009,'#333c40');
     for(const off of [.12,.73])hardware(hx+plateWidth*.22,hy+handleHeight*off,z-projection,plateWidth*.56,handleHeight*.15,projection,'#606c72');
     hardware(hx+plateWidth*.19,hy+handleHeight*.09,z-projection-.009,plateWidth*.62,handleHeight*.81,.012,'#a2aeb3');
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
 function transform(p,amount,x,y,w,h,a,c,t,z){
  if(!amount)return null;
  const left=t,right=w-t-a,high=h-t-c,low=t;
  switch(p.motion){
   case 'slideL': return {dx:(Math.max(left,x-a)-x)*amount,dz:z*.38*amount};
   case 'slideR': return {dx:(Math.min(right,x+a)-x)*amount,dz:z*.38*amount};
   case 'foldL': return {dx:(left+p.col*t*.8-x)*amount,yAngle:(p.col%2?-1:1)*1.34*amount,pivotX:x,pivotZ:z*.48};
   case 'foldR': return {dx:(right-(p.columns-p.col-1)*t*.8-x)*amount,yAngle:(p.col%2?1:-1)*1.34*amount,pivotX:x+a,pivotZ:z*.48};
   case 'swingL': return {yAngle:-1.40*amount,pivotX:x,pivotZ:z*.48};
   case 'swingR': return {yAngle:1.40*amount,pivotX:x+a,pivotZ:z*.48};
   case 'up': return {dy:(high-y)*amount,dz:(p.row+1)*z*.23*amount};
   case 'down': return {dy:(low-y)*amount,dz:(p.row+1)*z*.23*amount};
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
 return {labels,options,glaze,hasHandle,supportsBlind,panels,geometry,vertices,motionSequence,sequenceProgress,profileGeometry,linkedGiyotin};
})();

