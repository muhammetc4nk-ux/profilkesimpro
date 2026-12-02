package com.profilkesim.pro;

public final class UiAuditFixtureActivity extends MainActivity {
 private PhotoResult<DrawingDimensions> scan;
 @Override boolean isAuditFixture(){return true;}
 @Override void requestSlideMasterScan(Runnable started,PhotoResult<DrawingDimensions> complete,Runnable failed) {
  if(scan!=null)return;
  scan=complete;
  started.run();
 }

 boolean finishSyntheticScan(){
  if(scan==null)return false;
  PhotoResult<DrawingDimensions> callback=scan;
  scan=null;
  callback.accept(new DrawingDimensions(25200,21100));
  return true;
 }
}
