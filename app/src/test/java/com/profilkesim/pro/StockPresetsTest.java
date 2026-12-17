package com.profilkesim.pro;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public final class StockPresetsTest {
 @Test public void appliesEveryProfileIncludingHiddenPages(){
  Map<String,String> stock=new LinkedHashMap<>();
  stock.put("B15082","6000");stock.put("B15099","6500");stock.put("NAME:MANUAL","5000");
  StockPresets.apply(stock,7000);
  assertEquals(Arrays.asList("7000","7000","7000"),new ArrayList<>(stock.values()));
  StockPresets.apply(stock,6000);
  assertEquals(Arrays.asList("6000","6000","6000"),new ArrayList<>(stock.values()));
  assertEquals(7000,StockPresets.normalize(7000));
  assertEquals(6000,StockPresets.normalize(0));
 }
 @Test public void appliesAllPaintOrdersButDoesNotChangeActualInventory(){
  PaintCutPlan.Order a=new PaintCutPlan.Order(),b=new PaintCutPlan.Order();b.included=false;
  a.rows.add(new PaintCutPlan.Row("B15082","A",20000,2,60000));
  b.rows.add(new PaintCutPlan.Row("B15099","B",21000,3,65000));
  PaintCutPlan.Stock existing=new PaintCutPlan.Stock("Albert","B15082",42000,1,"");
  assertEquals(2,PaintCutPlan.applyStockPreset(Arrays.asList(a,b),7000));
  assertEquals(70000,a.rows.get(0).stock);assertEquals(70000,b.rows.get(0).stock);
  assertEquals(20000,a.rows.get(0).net);assertEquals(2,a.rows.get(0).qty);
  assertEquals(42000,existing.length);assertEquals(1,existing.qty);
  PaintCutPlan.applyStockPreset(Arrays.asList(a,b),6000);
  assertEquals(60000,a.rows.get(0).stock);assertEquals(60000,b.rows.get(0).stock);
 }
}
