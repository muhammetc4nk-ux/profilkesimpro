package com.profilkesim.pro;

/** Relative contrast, not absolute darkness: faint zeros on blue/grey paper are still ink. */
final class PaintCellInk {
 private PaintCellInk() {}
 static int[][] normalize(int[][] grey, int strength) {
  int h=grey.length,w=grey[0].length;
  int[] hist=new int[256];
  // Sample the already isolated interior, not the printed table ruling.
  for(int[] line:grey)for(int c:line)hist[c]++;
  int background=255,seen=0;
  while(background>0&&(seen+=hist[background])<w*h/2)background--;
  int dark=0;seen=0;
  while(dark<255&&(seen+=hist[dark])<Math.max(2,w*h/180))dark++;
  int contrast=background-dark;
  int threshold=Math.max(5, Math.max(contrast/strength, 8));
  int[][] output=new int[h][w];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int delta=background-grey[y][x];
   // Keep antialiasing, but boost weak print against the local paper.
   int level=delta<threshold?255:Math.max(0,255-(delta-threshold+2)*10);
   output[y][x]=0xff000000|level<<16|level<<8|level;
  }
  return output;
 }
 static boolean zero(int[][] grey) {
  int h=grey.length,w=grey[0].length;
  int[] hist=new int[256];
  for(int[] line:grey)for(int c:line)hist[c]++;
  int background=255,seen=0;
  while(background>0&&(seen+=hist[background])<w*h/2)background--;
  int dark=0;seen=0;
  while(dark<255&&(seen+=hist[dark])<Math.max(2,w*h/300))dark++;
  int contrast=background-dark;
  if(contrast<12)return false;
  int votes=0;
  for(int percent:new int[]{30,40,50,60,70,80}){
   int[][] ink=new int[h][w];
   int threshold=background-Math.max(8,contrast*percent/100);
   for(int y=0;y<h;y++)for(int x=0;x<w;x++)ink[y][x]=grey[y][x]<=threshold?0xff000000:0xffffffff;
   removePeripheralSpecks(ink);
   if(ZeroCell.matches((y,row)->System.arraycopy(ink[y],0,row,0,row.length),w,
      new CutSheet.Bounds(0,0,w,h),false))votes++;
  }
  return votes>=2;
 }
 private static void removePeripheralSpecks(int[][] ink) {
  int h=ink.length,w=ink[0].length;
  boolean[] seen=new boolean[h*w];int[] queue=new int[h*w];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int id=y*w+x;if(seen[id]||ink[y][x]!=0xff000000)continue;
   int tail=1;queue[0]=id;seen[id]=true;boolean central=false;
   for(int k=0;k<tail;k++){
    int xx=queue[k]%w,yy=queue[k]/w;
    if(xx>w*.25&&xx<w*.75&&yy>h*.25&&yy<h*.75)central=true;
    for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
     int nx=xx+dx,ny=yy+dy;if(nx<0||nx>=w||ny<0||ny>=h)continue;
     int n=ny*w+nx;if(!seen[n]&&ink[ny][nx]==0xff000000){seen[n]=true;queue[tail++]=n;}
    }
   }
   if(!central&&tail<=Math.max(6,w*h/600))for(int k=0;k<tail;k++)ink[queue[k]/w][queue[k]%w]=0xffffffff;
  }
 }
}
