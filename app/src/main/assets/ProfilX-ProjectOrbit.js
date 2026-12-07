/* Read-only viewer for the GLB snapshot attached to a customer approval link. */
(() => {
 'use strict';

 const canvas=document.getElementById('project-model-view');
 if(!canvas)return;
 const poster=document.getElementById('project-model-poster');
 const controls=document.getElementById('project-model-controls');
 const status=document.getElementById('project-model-status');
 const initial={yaw:-.52,pitch:.48,zoom:1};
 const camera={...initial};
 const limit=Math.PI/2;
 const pointers=new Map();
 let requestFrame=0;

 const vertexSource=`#version 300 es
 in vec3 coordinate;
 uniform vec3 center;
 uniform vec4 angle;
 uniform float verticalOffset;
 uniform vec3 scale;
 out vec3 surface;
 void main(){
   vec3 p=coordinate-center;
   p.y+=verticalOffset;
   float x=angle.x*p.x+angle.y*p.z;
   float z=-angle.y*p.x+angle.x*p.z;
   surface=vec3(x,angle.z*p.y+angle.w*z,-angle.w*p.y+angle.z*z);
   gl_Position=vec4(surface.xy*scale.xy,-surface.z*scale.z,1.0);
 }`;
 const fragmentSource=`#version 300 es
 precision highp float;
 in vec3 surface;
 uniform vec4 paint;
 out vec4 color;
 void main(){
   vec3 normal=normalize(cross(dFdx(surface),dFdy(surface)));
   float light=0.62+0.48*abs(dot(normal,normalize(vec3(-0.4,0.7,0.7))));
   color=vec4(paint.rgb*light,paint.a);
 }`;

 function readModel(buffer){
  const bytes=new DataView(buffer);
  if(buffer.byteLength<28||bytes.getUint32(0,true)!==0x46546c67||bytes.getUint32(4,true)!==2||
     bytes.getUint32(8,true)!==buffer.byteLength)throw Error('GLB header');
  const end=20+bytes.getUint32(12,true);
  if(end+8>buffer.byteLength||bytes.getUint32(16,true)!==0x4e4f534a||
     bytes.getUint32(end+4,true)!==0x004e4942||
     bytes.getUint32(end,true)!==buffer.byteLength-end-8)throw Error('GLB chunks');
  const model=JSON.parse(new TextDecoder().decode(new Uint8Array(buffer,20,end-20)));
  const start=end+8;
  function read(index,type,components){
   const accessor=model.accessors[index],view=model.bufferViews[accessor.bufferView];
   const offset=(view.byteOffset||0)+(accessor.byteOffset||0),length=accessor.count*components;
   if(view.buffer!==0||view.byteStride||!Number.isInteger(offset)||offset<0||!Number.isSafeInteger(length)||
      length<1||start+offset+length*type.BYTES_PER_ELEMENT>buffer.byteLength)throw Error('GLB accessor');
   return new type(buffer,start+offset,length);
  }
  const min=[Infinity,Infinity,Infinity],max=[-Infinity,-Infinity,-Infinity];
  const batches=model.meshes[0].primitives.map(part=>{
   if((part.mode??4)!==4||model.accessors[part.attributes.POSITION].componentType!==5126)throw Error('GLB mesh');
   const vertices=read(part.attributes.POSITION,Float32Array,3);
   const componentType=model.accessors[part.indices].componentType;
   if(componentType!==5123&&componentType!==5125)throw Error('GLB indices');
   const indices=read(part.indices,componentType===5125?Uint32Array:Uint16Array,1);
   if(indices.length%3||indices.some(value=>value>=vertices.length/3))throw Error('GLB index range');
   const low=[Infinity,Infinity,Infinity],high=[-Infinity,-Infinity,-Infinity];
   for(let i=0;i<vertices.length;i++){
    const coordinate=vertices[i],axis=i%3;
    if(!Number.isFinite(coordinate))throw Error('GLB coordinate');
    low[axis]=Math.min(low[axis],coordinate);high[axis]=Math.max(high[axis],coordinate);
    min[axis]=Math.min(min[axis],coordinate);max[axis]=Math.max(max[axis],coordinate);
   }
   const rgba=model.materials[part.material].pbrMetallicRoughness.baseColorFactor;
   if(rgba.length!==4||rgba.some(value=>!Number.isFinite(value)||value<0||value>1))throw Error('GLB material');
   const sashMotion=part.extras?.profilxSashMotion;
   if(sashMotion){
    const {travel,driver,duration}=sashMotion;
    if(![travel,driver,duration].every(Number.isFinite)||travel<=0||driver<travel||driver>20||duration<1||duration>180000)
     throw Error('GLB sash motion');
    min[1]=Math.min(min[1],low[1]-travel);
   }
   return {vertices,indices,rgba,sashMotion,center:low.map((value,axis)=>(value+high[axis])/2)};
  });
  const radius=Math.hypot(...max.map((value,axis)=>(value-min[axis])/2));
  if(!Number.isFinite(radius)||radius<=0)throw Error('GLB bounds');
  return {center:min.map((value,axis)=>(value+max[axis])/2),radius,batches};
 }

 function makeRenderer(gl,model){
  const shader=(kind,source)=>{
   const shader=gl.createShader(kind);
   gl.shaderSource(shader,source);
   gl.compileShader(shader);
   if(!gl.getShaderParameter(shader,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(shader));
   return shader;
  };
  const program=gl.createProgram();
  gl.attachShader(program,shader(gl.VERTEX_SHADER,vertexSource));
  gl.attachShader(program,shader(gl.FRAGMENT_SHADER,fragmentSource));
  gl.linkProgram(program);
  if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(program));
  gl.useProgram(program);
  const coordinate=gl.getAttribLocation(program,'coordinate');
  const uniform=Object.fromEntries(['center','angle','scale','paint','verticalOffset'].map(key=>[key,gl.getUniformLocation(program,key)]));
  gl.uniform3fv(uniform.center,model.center);
  const batches=model.batches.map(({vertices,indices,rgba,center,sashMotion})=>{
   const vao=gl.createVertexArray();
   gl.bindVertexArray(vao);
   const vertexBuffer=gl.createBuffer(),indexBuffer=gl.createBuffer();
   gl.bindBuffer(gl.ARRAY_BUFFER,vertexBuffer);
   gl.bufferData(gl.ARRAY_BUFFER,vertices,gl.STATIC_DRAW);
   gl.enableVertexAttribArray(coordinate);
   gl.vertexAttribPointer(coordinate,3,gl.FLOAT,false,0,0);
   gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER,indexBuffer);
   gl.bufferData(gl.ELEMENT_ARRAY_BUFFER,indices,gl.STATIC_DRAW);
   return {vao,rgba,center,sashMotion,count:indices.length,type:indices instanceof Uint32Array?gl.UNSIGNED_INT:gl.UNSIGNED_SHORT};
  });
  const opaque=batches.filter(batch=>batch.rgba[3]===1), transparent=batches.filter(batch=>batch.rgba[3]<1);
  const offset=(batch,time)=>{
   const motion=batch.sashMotion;
   if(!motion)return 0;
   const t=Math.min(1,time/motion.duration);
   return -Math.min(motion.travel,motion.driver*t*t*(3-2*t));
  };
  const drawBatch=(batch,time)=>{
   gl.uniform4fv(uniform.paint,batch.rgba);
   gl.uniform1f(uniform.verticalOffset,offset(batch,time));
   gl.bindVertexArray(batch.vao);
   gl.drawElements(gl.TRIANGLES,batch.count,batch.type,0);
  };
  gl.enable(gl.DEPTH_TEST);
  gl.blendFunc(gl.SRC_ALPHA,gl.ONE_MINUS_SRC_ALPHA);
  gl.clearColor(.09,.18,.23,1);
  return time=>{
   const ratio=Math.min(2,window.devicePixelRatio||1);
   const width=Math.max(1,Math.round(canvas.clientWidth*ratio));
   const height=Math.max(1,Math.round(canvas.clientHeight*ratio));
   if(canvas.width!==width||canvas.height!==height){canvas.width=width;canvas.height=height;}
   gl.viewport(0,0,width,height);
   gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
   const c=Math.cos(camera.yaw),s=Math.sin(camera.yaw),cp=Math.cos(camera.pitch),sp=Math.sin(camera.pitch);
   gl.uniform4f(uniform.angle,c,s,cp,sp);
   const fit=.93*camera.zoom/model.radius;
   gl.uniform3f(uniform.scale,fit*Math.min(1,height/width),fit*Math.min(1,width/height),.99/model.radius);
   opaque.forEach(batch=>drawBatch(batch,time));
   const depth=batch=>{
    const [x,y,z]=batch.center;
    return cp*(-s*x+c*z)-sp*(y+offset(batch,time));
   };
   transparent.sort((a,b)=>depth(a)-depth(b));
   gl.enable(gl.BLEND);gl.depthMask(false);
   transparent.forEach(batch=>drawBatch(batch,time));
   gl.depthMask(true);gl.disable(gl.BLEND);
  };
 }

 function connect(draw,travelTime){
  const hold=650, duration=travelTime*2+hold*2;
  let playing=false,position=0,lastFrame=0,slider,play;
  const showFrame=()=>{
   const stroke=Math.min(position,duration-position);
   draw(Math.min(travelTime,Math.max(0,stroke-hold)));
   if(slider)slider.value=String(position);
  };
  const schedule=()=>{
   if(requestFrame)return;
   requestFrame=requestAnimationFrame(now=>{
    requestFrame=0;
    if(playing){
     if(lastFrame)position=(position+Math.min(50,now-lastFrame))%duration;
     lastFrame=now;
    }
    showFrame();
    if(playing)schedule();
   });
  };
  if(travelTime){
   play=document.createElement('button');
   play.type='button';
   const setPlayback=active=>{
    playing=active;
    lastFrame=0;
    play.textContent=active?'Hareketi duraklat':'Aç / kapa hareketini oynat';
    play.setAttribute('aria-pressed',String(active));
    schedule();
   };
   play.addEventListener('click',()=>setPlayback(!playing));
   setPlayback(false);
   const label=document.createElement('label');
   label.textContent='Cam hareketi ';
   slider=document.createElement('input');
   slider.type='range';slider.min='0';slider.max=String(duration);slider.step='1';slider.value='0';
   slider.addEventListener('input',()=>{
    position=Number(slider.value);
    setPlayback(false);
   });
   label.append(slider);
   controls.append(document.createElement('br'),play,label);
   document.querySelector('video')?.addEventListener('play',()=>setPlayback(false));
   canvas.addEventListener('webglcontextlost',()=>{playing=false;},{once:true});
  }
  const turn=(dx,dy)=>{
   camera.yaw+=dx;
   camera.pitch=Math.max(-limit,Math.min(limit,camera.pitch+dy));
   schedule();
  };
  const zoom=ratio=>{
   camera.zoom=Math.max(.6,Math.min(6,camera.zoom*ratio));
   schedule();
  };
  const distance=(a,b)=>Math.hypot(a.x-b.x,a.y-b.y);
  canvas.addEventListener('pointerdown',event=>{
   if(event.button!==0||pointers.size===2)return;
   pointers.set(event.pointerId,{x:event.clientX,y:event.clientY});
   canvas.setPointerCapture(event.pointerId);
  });
  canvas.addEventListener('pointermove',event=>{
   const last=pointers.get(event.pointerId);
   if(!last)return;
   const point={x:event.clientX,y:event.clientY};
   pointers.set(event.pointerId,point);
   if(pointers.size===1){turn((last.x-point.x)/160,(last.y-point.y)/160);return;}
   const other=[...pointers.entries()].find(([id])=>event.pointerId!==id)[1];
   const previous=distance(last,other);
   if(previous>1)zoom(distance(point,other)/previous);
  });
  for(const event of ['pointerup','pointercancel','lostpointercapture'])
   canvas.addEventListener(event,event=>pointers.delete(event.pointerId));
  canvas.addEventListener('wheel',event=>{event.preventDefault();zoom(Math.exp(-event.deltaY*.002));},{passive:false});
  canvas.addEventListener('keydown',event=>{
   const directions={ArrowLeft:[.15,0],ArrowRight:[-.15,0],ArrowUp:[0,.15],ArrowDown:[0,-.15]};
   if(directions[event.key])turn(...directions[event.key]);
   else if(event.key==='+'||event.key==='=')zoom(1.22);
   else if(event.key==='-')zoom(1/1.22);
   else return;
   event.preventDefault();
  });
  const views={front:[0,0],rear:[Math.PI,0],top:[0,-limit],bottom:[0,limit],reset:[initial.yaw,initial.pitch]};
  controls.addEventListener('click',event=>{
   const view=event.target.closest('button')?.dataset.view;
   if(!view)return;
   if(view==='zoom-in'||view==='zoom-out'){zoom(view==='zoom-in'?1.22:1/1.22);return;}
   [camera.yaw,camera.pitch]=views[view];
   if(view==='reset')camera.zoom=initial.zoom;
   schedule();
  });
  new ResizeObserver(schedule).observe(canvas);
  showFrame();
 }

 function showPoster(){
  canvas.hidden=controls.hidden=true;
  poster.hidden=false;
  status.textContent='Bu cihazda 3B model açılamadı. Görsel önizleme gösteriliyor.';
 }
 async function start(){
  const gl=canvas.getContext('webgl2',{antialias:true,alpha:false});
  if(!gl)throw Error('WebGL 2');
  const response=await fetch(canvas.dataset.model);
  if(!response.ok)throw Error('Model download');
  const model=readModel(await response.arrayBuffer());
  const render=makeRenderer(gl,model);
  const duration=model.batches.reduce((max,batch)=>Math.max(max,batch.sashMotion?.duration||0),0);
  canvas.addEventListener('webglcontextlost',showPoster,{once:true});
  canvas.hidden=controls.hidden=false;
  poster.hidden=true;
  status.textContent='';
  connect(render,duration);
 }
 start().catch(showPoster);
})();
