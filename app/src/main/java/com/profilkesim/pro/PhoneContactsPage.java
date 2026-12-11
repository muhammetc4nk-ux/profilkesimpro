package com.profilkesim.pro;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.json.JSONException;

final class PhoneContactsPage {
 private static final Executor IO = Executors.newSingleThreadExecutor();
 private static final int PAGE_SIZE = 35;
 private static final Locale TURKISH = new Locale("tr", "TR");

 private final MainActivity activity;
 private final String account;
 private final LinearLayout container;
 private final EditText search;
 private final TextView status;
 private final LinearLayout rows;
 private final Button sync;
 private final Button more;
 private int limit = PAGE_SIZE;
 private List<PhoneContactDirectory.Entry> entries = new ArrayList<>();

 PhoneContactsPage(MainActivity activity, Runnable companyDirectories) {
  this.activity = activity;
  account = activity.historyAccount();
  container = activity.body;
  activity.note("Telefon rehberinizin bir kopyası bu cihazda, ProfilX hesabınıza özel olarak saklanır.");
  sync = activity.button("Telefonumdaki kişileri senkronize et", this::requestSync);
  sync.setEnabled(false);
  activity.button("Firma ve müşteri rehberleri", companyDirectories);
  search = activity.input("Kişi adı veya telefon numarası ara", "");
  search.setSingleLine(true);
  search.addTextChangedListener(new TextWatcher() {
   @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
   @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
    limit = PAGE_SIZE;
    render();
   }
   @Override public void afterTextChanged(Editable text) {}
  });
  status = activity.text("", 14);
  status.setTextColor(0xffdff5ff);
  status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  container.addView(status);
  rows = new LinearLayout(activity);
  rows.setOrientation(LinearLayout.VERTICAL);
  container.addView(rows);
  more = activity.button("Daha fazla kişi göster", () -> {
   limit += PAGE_SIZE;
   render();
  });
  more.setVisibility(View.GONE);
 }

 void load() {
  if (account == null) {
   status.setText("Telefon rehberini kullanmak için hesabınıza giriş yapın.");
   return;
  }
  loadContacts(false);
 }

 private boolean active() {
  return !activity.isDestroyed() && !activity.isFinishing() && activity.body == container
   && account != null && account.equals(activity.historyAccount());
 }

 private void requestSync() {
  if (!active()) return;
  if (activity.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
   loadContacts(true);
   return;
  }
  sync.setEnabled(false);
  activity.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, MainActivity.PHONE_CONTACTS_PERMISSION);
 }

 void permissionResult(boolean granted) {
  if (!active()) return;
  if (granted) loadContacts(true);
  else {
   sync.setEnabled(true);
   status.setText("Rehber izni verilmedi. İzni Android uygulama ayarlarından açabilirsiniz.");
  }
 }

 private void loadContacts(boolean refresh) {
  Context context = activity.getApplicationContext();
  sync.setEnabled(false);
  status.setText(refresh ? "Telefon rehberi eşitleniyor…" : "Kayıtlı kişiler yükleniyor…");
  IO.execute(() -> {
   try {
    List<PhoneContactDirectory.Entry> result = refresh
     ? PhoneContactDirectory.sync(context, account) : PhoneContactDirectory.load(context, account);
    activity.runOnUiThread(() -> {
     if (!active()) return;
     entries = result;
     limit = PAGE_SIZE;
     sync.setEnabled(true);
     render();
    });
   } catch (IOException | JSONException | RuntimeException error) {
    activity.runOnUiThread(() -> {
     if (!active()) return;
     sync.setEnabled(true);
     status.setText(refresh ? "Telefon rehberi eşitlenemedi. Mevcut kayıtlar saklandı."
      : "Telefon rehberi açılamadı. Telefonunuzdan yeniden eşitleyebilirsiniz.");
    });
   }
  });
 }

 private void render() {
  if (more == null) return;
  String query = search.getText().toString().trim().toLowerCase(TURKISH);
  String digits = query.replaceAll("[^0-9]", "");
  boolean phoneQuery = !digits.isEmpty() && query.matches("[+0-9 ().-]+");
  rows.removeAllViews();
  int matches = 0;
  for (PhoneContactDirectory.Entry contact : entries) {
   boolean match = contact.name.toLowerCase(TURKISH).contains(query)
    || phoneQuery && matchesNumber(contact, digits);
   if (!match) continue;
   if (matches++ >= limit) continue;
   String title = contact.numbers.isEmpty() ? contact.name : contact.name + "  •  " + contact.numbers.values().iterator().next().display;
   Button row = activity.button(rows, title, () -> open(contact));
   row.setMinLines(1);
   row.setMaxLines(2);
  }
  more.setVisibility(matches > limit ? View.VISIBLE : View.GONE);
  status.setText(entries.isEmpty() ? "Telefonumdaki kişileri senkronize et düğmesine dokunun."
   : query.isEmpty() ? entries.size() + " kayıtlı kişi" : matches + " eşleşen kişi");
 }

 private boolean matchesNumber(PhoneContactDirectory.Entry contact, String digits) {
  for (PhoneContactDirectory.Number number : contact.numbers.values()) {
   if (number.international.contains(digits) || number.display.replaceAll("[^0-9]", "").contains(digits)) return true;
  }
  return false;
 }

 private void open(PhoneContactDirectory.Entry contact) {
  if (!active()) return;
  List<PhoneContactDirectory.Number> numbers = new ArrayList<>(contact.numbers.values());
  AlertDialog.Builder dialog = new AlertDialog.Builder(activity).setTitle(contact.name)
   .setNegativeButton("Kapat", null);
  if (numbers.isEmpty()) {
   dialog.setMessage("Bu kişinin telefon numarası yok.").show();
   return;
  }
  String[] labels = new String[numbers.size()];
  for (int i = 0; i < numbers.size(); i++) {
   PhoneContactDirectory.Number number = numbers.get(i);
   labels[i] = number.display + (number.international.isEmpty() ? "" : " · WhatsApp");
  }
  dialog.setItems(labels, (window, index) -> openWhatsApp(numbers.get(index))).show();
 }

 private void openWhatsApp(PhoneContactDirectory.Number number) {
  if (!active()) return;
  if (!number.international.matches("[1-9][0-9]{6,14}")) {
   Toast.makeText(activity, "WhatsApp için geçerli bir uluslararası numara gerekli.", Toast.LENGTH_LONG).show();
   return;
  }
  try {
   activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + number.international)));
  } catch (ActivityNotFoundException error) {
   Toast.makeText(activity, "WhatsApp bağlantısı açılamadı.", Toast.LENGTH_LONG).show();
  }
 }
}
