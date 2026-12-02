package com.profilkesim.pro;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class UiAuditRules {
 static final String HOME="home", BALCONY="balcony", ALBERT="albert", ALBERT_LOCK="albert.lock",
  SLIDE_FOLDER="slide.folder", SLIDE_FORM="slide.form", SLIDE_RESULT="slide.result",
  PVC="pvc", THERMAL="thermal",WORKSHOP="workshop", WORKSPACE="workspace",PDF="pdf", OTHER="other";

 private static final Map<String,List<String>> ROUTES;
 static {
  Map<String,List<String>> routes=new LinkedHashMap<>();
  routes.put(HOME,Arrays.asList("home.balcony","home.pvc","home.thermal","home.composite","home.aldox","home.c60"));
  routes.put(BALCONY,Arrays.asList("balcony.drawing","balcony.albert","nav.home"));
  routes.put(ALBERT_LOCK,Collections.singletonList("albert.enter"));
  routes.put(ALBERT,Arrays.asList("albert.slide","nav.home"));
  routes.put(SLIDE_FOLDER,Arrays.asList("slide.new","slide.scan.new","slide.folder.back"));
  routes.put(SLIDE_FORM,Arrays.asList("slide.width","slide.height","slide.scan","slide.calculate","slide.form.back"));
  routes.put(SLIDE_RESULT,Arrays.asList("slide.pdf","slide.edit"));
  routes.put(PVC,Arrays.asList("pvc.drawing","pvc.photo","pvc.scan","nav.home"));
  routes.put(THERMAL,Arrays.asList("thermal.drawing","nav.home"));
  routes.put(WORKSHOP,Arrays.asList("workshop.catalog","workshop.new","workshop.scan","nav.home"));
  routes.put(WORKSPACE,Collections.singletonList("workspace.back"));
  routes.put(PDF,Arrays.asList("pdf.close","pdf.next","pdf.download"));
  ROUTES=Collections.unmodifiableMap(routes);
 }

 static List<String> required(String route) { return ROUTES.getOrDefault(route,Collections.emptyList()); }
 static boolean knownRoute(String route) { return OTHER.equals(route)||ROUTES.containsKey(route); }

 static boolean knownControl(String control) {
  if("audit.report".equals(control)||"slide.resume".equals(control)||"slide.scan.apply".equals(control))return true;
  for(List<String> required:ROUTES.values())if(required.contains(control))return true;
  return false;
 }

 static boolean belongs(String route,String control) {
  if("audit.report".equals(control))return true;
  if(SLIDE_FOLDER.equals(route)&&"slide.resume".equals(control))return true;
  if(SLIDE_FORM.equals(route)&&"slide.scan.apply".equals(control))return true;
  if(OTHER.equals(route))return true;
  return required(route).contains(control);
 }

 static boolean knownEvent(String event) {
  return Arrays.asList("screen","tap","back","overlay_open","overlay_close","scan_started","scan_ready",
   "scan_empty","scan_failed","scan_applied","report").contains(event);
 }
}
