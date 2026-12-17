package com.profilkesim.pro;
/** Sound envelope only: this detects a sustained loud event, not proof of a physical cut. */
final class SoundCutDetector {
 enum Event { NONE, START, END }
 private final double threshold;
 private int loud,quiet;
 private boolean active;
 SoundCutDetector(double threshold){this.threshold=threshold;}
 Event sample(double db){
  if(!active){
   if(db>=threshold)loud++;else loud=0;
   if(loud>=3){active=true;loud=quiet=0;return Event.START;}
  }else{
   if(db<threshold-4)quiet++;else quiet=0;
   if(quiet>=8){active=false;loud=quiet=0;return Event.END;}
  }
  return Event.NONE;
 }
 boolean active(){return active;}
 static double db(short[] samples,int count){
  if(count<=0)return -90;
  double energy=0;for(int i=0;i<count;i++){double s=samples[i]/32768.0;energy+=s*s;}
  return Math.max(-90,10*Math.log10(Math.max(1e-9,energy/count)));
 }
 static double threshold(double idle,double saw){
  if(saw-idle<8)throw new IllegalArgumentException("Testere sesi ortam sesinden yeterince ayrılmadı. Telefonu güvenli noktada yeniden konumlandırın.");
  return idle+(saw-idle)*.55;
 }
}
