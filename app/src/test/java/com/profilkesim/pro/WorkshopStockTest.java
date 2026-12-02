package com.profilkesim.pro;

import static org.junit.Assert.*;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class WorkshopStockTest {
 @Test public void usesMatchingRemnantsOnceAndAccountsForKerf() {
  WorkshopStock.Remnant match = new WorkshopStock.Remnant("a", "B15082", "Antrasit", 24000);
  WorkshopStock.Remnant wrongColor = new WorkshopStock.Remnant("b", "B15082", "Beyaz", 30000);
  WorkshopStock.Remnant wrongProfile = new WorkshopStock.Remnant("c", "B15083", "Antrasit", 30000);
  List<WorkshopStock.Allocation> bars = WorkshopStock.pack(Arrays.asList(12000, 11850, 11000), 60000, 50,
   "B15082", "antrasit", Arrays.asList(wrongColor, match, wrongProfile));
  assertEquals(2, bars.size());
  assertSame(match, bars.get(0).source);
  assertEquals(50, bars.get(0).bar.remaining());
  assertNull(bars.get(1).source);
  assertEquals(Collections.singletonList(11000), bars.get(1).bar.pieces);
 }

 @Test public void keepsPositionAndAngleWhenConsumingRemnants() {
  TemaCutBatch.Result result = TemaCutBatch.pack(Collections.singletonMap("P7",
   Collections.singletonList(new TemaCutBatch.Line("T.3001", "Kasa", 18000, 1, "45°/90°"))),
   60000, 50, "Beyaz", Collections.singletonList(new WorkshopStock.Remnant("r", "T.3001", "Beyaz", 18100)));
  TemaCutBatch.Bar bar = result.profiles.get("T.3001").bars.get(0);
  assertNotNull(bar.remnant);
  assertEquals("P7", bar.pieces.get(0).position);
  assertEquals("45°/90°", bar.pieces.get(0).ends);
 }

 @Test public void calculatesQuoteFromMetresAndSquareMetres() {
  WorkshopQuote quote = new WorkshopQuote(12345, new BigDecimal("3.25"), new BigDecimal("80"),
   new BigDecimal("200"), new BigDecimal("45"), new BigDecimal("110"));
  assertEquals("98,76 TL", WorkshopQuote.display(quote.profile));
  assertEquals("903,76 TL", WorkshopQuote.display(quote.total));
  assertThrows(IllegalArgumentException.class, () -> WorkshopQuote.amount("-2", "Cam"));
 }
}
