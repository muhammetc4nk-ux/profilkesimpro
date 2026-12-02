package com.profilkesim.pro;

import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class ProfileColorPalette {
 private ProfileColorPalette() {}

 static void add(MainActivity app, String[] labels, int[] colors, int[] selected) {
  add(app, labels, colors, selected, () -> {});
 }

 static void add(MainActivity app, String[] labels, int[] colors, int[] selected, Runnable onChange) {
  Button button = app.button("Renk kartelası · " + labels[selected[0]], () -> {});
  button.setOnClickListener(view -> {
   LinearLayout palette = new LinearLayout(app);
   palette.setOrientation(LinearLayout.VERTICAL);
   palette.setPadding(app.dp(14), app.dp(3), app.dp(14), app.dp(8));
   ScrollView scroll = new ScrollView(app);
   scroll.addView(palette);
   AlertDialog dialog = new AlertDialog.Builder(app).setTitle("Profil renk kartelası")
    .setView(scroll).setNegativeButton("Kapat", null).create();
   for (int i = 0; i < labels.length; i++) {
    final int index = i;
    LinearLayout row = new LinearLayout(app);
    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    row.setMinimumHeight(app.dp(48));
    android.graphics.drawable.GradientDrawable chip = new android.graphics.drawable.GradientDrawable();
    chip.setColor(colors[i]);
    chip.setCornerRadius(app.dp(4));
    chip.setStroke(app.dp(1), 0xff7d9299);
    View swatch = new View(app);
    swatch.setBackground(chip);
    row.addView(swatch, new LinearLayout.LayoutParams(app.dp(38), app.dp(30)));
    TextView label = new TextView(app);
    label.setPadding(app.dp(10), 0, 0, 0);
    label.setText(labels[i] + (i == selected[0] ? "  ✓" : ""));
    row.addView(label);
    row.setFocusable(true);
    row.setOnClickListener(item -> {
     selected[0] = index;
     button.setText("Renk kartelası · " + labels[index]);
     dialog.dismiss();
     onChange.run();
    });
    palette.addView(row, new LinearLayout.LayoutParams(-1, -2));
   }
   dialog.show();
  });
 }
}
