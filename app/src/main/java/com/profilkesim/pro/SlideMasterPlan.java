package com.profilkesim.pro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Slidemaster Twin with the 42 × 123 mm threshold shown in the supplied production sheet. */
final class SlideMasterPlan {
 static final String SYSTEM = "SLIDEMASTER TWIN (EŞİKLİ)";
 static final int STOCK = 60000, KERF = 50, PANELS = 3;
 static final int GLASS_WIDTH_ALLOWANCE = 30, GLASS_HEIGHT_ALLOWANCE = 2200;
 private static final int SASH_WIDTH_ALLOWANCE = 1630;
 static final int MIN_PANELS = 2, MAX_PANELS = 4;
 static final int FRAME_WIDTH_ALLOWANCE = 220, FRAME_HEIGHT_ALLOWANCE = 840;
 // Only the total deduction for the photographed three-panel assembly is available.
 private static final int ESTIMATED_JOINT_ALLOWANCE = (SASH_WIDTH_ALLOWANCE - FRAME_WIDTH_ALLOWANCE) / (PANELS - 1);

 enum StackSide {
  LEFT("Sol camdan içten dışa"), RIGHT("Sağ camdan içten dışa");
  final String label;
  StackSide(String label) { this.label = label; }

  int railForPanel(int zeroBasedIndex, int panels) {
   return this == LEFT ? zeroBasedIndex + 1 : panels - zeroBasedIndex;
  }
 }

 static final class Order {
  final int width, workingWidth, height, sashWidth, innerWidth, innerHeight, panels, jointDeduction;
  final boolean customInnerWidth, customInnerHeight;
  final StackSide stackSide;

  Order(int width, int height) {
   this(width, height, 0, 0, PANELS, StackSide.RIGHT, -1);
  }

  Order(int width, int height, int measuredInnerWidth, int measuredInnerHeight, int panels,
        StackSide stackSide, int measuredJointDeduction) {
   if (panels < MIN_PANELS || panels > MAX_PANELS)
    throw new IllegalArgumentException("Cam adedi 2–4 arasında olmalı.");
   if (width <= FRAME_WIDTH_ALLOWANCE || height <= GLASS_HEIGHT_ALLOWANCE)
    throw new IllegalArgumentException("Dış en ve yükseklik, cam ve profil paylarını karşılamalı.");
   if (measuredJointDeduction < -1) throw new IllegalArgumentException("Yatay kanat payı negatif olamaz.");
   if (measuredInnerWidth < 0 || measuredInnerHeight < 0
    || measuredInnerWidth >= width || measuredInnerHeight >= height)
    throw new IllegalArgumentException("İç ölçüler dış ölçülerden küçük olmalı.");
   this.width = width;
   this.height = height;
   this.panels = panels;
   this.stackSide = stackSide;
   customInnerWidth = measuredInnerWidth > 0;
   customInnerHeight = measuredInnerHeight > 0;
   jointDeduction = measuredJointDeduction >= 0 ? measuredJointDeduction : ESTIMATED_JOINT_ALLOWANCE * (panels - 1);
   int clearWidth = customInnerWidth ? measuredInnerWidth : width - FRAME_WIDTH_ALLOWANCE;
   if (clearWidth <= jointDeduction) throw new IllegalArgumentException("İç en, yatay kanat payından büyük olmalı.");
   sashWidth = Math.round((clearWidth - jointDeduction) / (10f * panels)) * 10;
   innerWidth = customInnerWidth ? measuredInnerWidth : sashWidth * panels + jointDeduction;
   innerHeight = customInnerHeight ? measuredInnerHeight : height - FRAME_HEIGHT_ALLOWANCE;
   workingWidth = innerWidth + FRAME_WIDTH_ALLOWANCE;
   if (innerHeight <= GLASS_HEIGHT_ALLOWANCE - FRAME_HEIGHT_ALLOWANCE)
    throw new IllegalArgumentException("İç yükseklik cam ve profil paylarını karşılamalı.");
  }

  String configuration() { return panels + " cam · Yan birleşim · " + stackSide.label; }
  boolean referenceConfiguration() { return panels == PANELS && jointDeduction == SASH_WIDTH_ALLOWANCE - FRAME_WIDTH_ALLOWANCE; }
 }

 enum Profile {
  FRAME("B15082", "42×123 Kasa üst profili", "", false),
  JAMB("B15083", "11×123 Yan dikme profili", "", false),
  SASH("B15085", "96×26 Kanat profili", "", false),
  PULL("B15086", "31×34 Kanat çektirme profili", "", false),
  SIDE_LOCK("B15087", "33×19 Yan birleşim kilit karşılık profili", "", false),
  ADJUSTMENT("B15081", "33×22 Yatay ayar profili", "", false),
  MULLION("B15099", "70×44 Çektirmeli kilit ara dikme profili", "", false),
  MIDDLE_LOCK("B15088", "59×27 Orta birleşim kilit karşılık profili", "", false),
  RAIL_H("B15092", "42×36 Tek ray profili", "Alt–üst", true),
  RAIL_V("B15092", "42×36 Tek ray profili", "Yanlar", true),
  COVER_H("B15091", "8×11 Tek ray kapak profili", "Alt–üst", true),
  COVER_V("B15091", "8×11 Tek ray kapak profili", "Yanlar", true),
  SCREEN_H("SİNEKLİK", "Sineklik profili", "Alt–üst", false),
  SCREEN_V("SİNEKLİK", "Sineklik profili", "Yanlar", false);

  final String code, name, section;
  final boolean miter;

  Profile(String code, String name, String section, boolean miter) {
   this.code = code;
   this.name = name;
   this.section = section;
   this.miter = miter;
  }

  String title() { return code + " · " + name + (section.isEmpty() ? "" : " · " + section); }

  boolean inReference() {
   switch (this) {
    case FRAME: case JAMB: case SASH: case PULL: case SIDE_LOCK: case MULLION: return true;
    default: return false;
   }
  }

  Cut sample(Order order) {
   switch (this) {
    case FRAME: return new Cut(this, order.innerWidth, 2, "İç (net) en");
    case JAMB: return new Cut(this, order.height, 2, "Dış yükseklik");
    case SASH:
     return new Cut(this, order.sashWidth, 2 * order.panels,
      "(İç en − yatay pay) / " + order.panels + " · tam mm");
    case PULL: return new Cut(this, order.innerHeight + 260, order.panels + 1, "İç boy + 26 mm");
    case SIDE_LOCK: return new Cut(this, order.innerHeight + 620, 2, "İç boy + 62 mm");
    case MULLION: return new Cut(this, order.innerHeight + 260, order.panels - 1, "İç boy + 26 mm");
    default: return new Cut(this, 0, 0, "Seçilmedi");
   }
  }
 }

 static final class Cut {
  final Profile profile;
  final int length, quantity;
  final String basis;

  Cut(Profile profile, int length, int quantity, String basis) {
   if (quantity < 0 || quantity > 100 || (quantity > 0 && length <= 0) || (quantity == 0 && length != 0))
    throw new IllegalArgumentException(profile.code + " için kesim boyunu ve adedi kontrol edin.");
   this.profile = profile;
   this.length = length;
   this.quantity = quantity;
   this.basis = basis;
  }
 }

 static int[] dimensionsFromReferenceRows(Map<String, int[]> rows) {
  int[] frame = rows.get(Profile.FRAME.code), jamb = rows.get(Profile.JAMB.code);
  if (frame == null || jamb == null || frame[0] <= 0 || jamb[0] <= 0) return null;
  int workingWidth = frame[0] + 220, height = jamb[0];
  if (workingWidth <= SASH_WIDTH_ALLOWANCE || workingWidth > ShopDimensions.MAX_TENTHS
   || height > ShopDimensions.MAX_TENTHS || height <= GLASS_HEIGHT_ALLOWANCE) return null;
  Order order = new Order(workingWidth, height);
  if (order.sashWidth <= GLASS_WIDTH_ALLOWANCE || order.workingWidth != workingWidth) return null;
  for (Profile profile : Profile.values()) {
   int[] values = rows.get(profile.code);
   if (!profile.inReference()) {
    if (values != null && (values[0] > 0 || values[1] > 0)) return null;
    continue;
   }
   Cut expected = profile.sample(order);
   if (values == null || expected.length != values[0] || expected.quantity != values[1]) return null;
  }
  return new int[]{workingWidth, height};
 }

 final Order order;
 final int glassWidth, glassHeight, color;
 final List<Cut> cuts;
 final Map<String, String> catalogueNames;

 SlideMasterPlan(Order order, int color) {
  this(order, color, Collections.emptyMap(), Collections.emptyMap());
 }

 SlideMasterPlan(Order order, int color, Map<String, Integer> adjustments, Map<String, String> names) {
  catalogueNames = Collections.unmodifiableMap(new java.util.LinkedHashMap<>(names));
  this.order = order;
  this.color = color;
  glassWidth = order.sashWidth - GLASS_WIDTH_ALLOWANCE;
  glassHeight = order.innerHeight - (GLASS_HEIGHT_ALLOWANCE - FRAME_HEIGHT_ALLOWANCE);
  if (glassWidth <= 0) throw new IllegalArgumentException("Dış en bu üç camlı sistem için çok küçük.");
  List<Cut> rows = new ArrayList<>();
  for (Profile profile : Profile.values()) {
   if (!profile.inReference()) continue;
   Cut cut = profile.sample(order);
   int correction = adjustments.getOrDefault(profile.code, 0);
   if (correction != 0) cut = new Cut(profile, cut.length + correction, cut.quantity,
    cut.basis + " · Katalog " + (correction > 0 ? "+" : "") + ShopDimensions.mm(correction) + " mm");
   if ((long) cut.length + KERF > STOCK)
    throw new IllegalArgumentException(profile.code + " kesimi, testere payıyla birlikte 6000 mm stoğa sığmıyor.");
   rows.add(cut);
  }
  cuts = Collections.unmodifiableList(rows);
 }
 String profileName(Profile profile) { return catalogueNames.getOrDefault(profile.code, profile.name); }

 String profileTitle(Profile profile) {
  return profile.code + " · " + profileName(profile) + (profile.section.isEmpty() ? "" : " · " + profile.section);
 }

}
