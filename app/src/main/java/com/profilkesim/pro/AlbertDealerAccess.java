package com.profilkesim.pro;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class AlbertDealerAccess {
 private AlbertDealerAccess() {}

 static boolean accepts(CharSequence input, String expectedHex) {
  if (input == null || expectedHex == null || !expectedHex.matches("[a-fA-F0-9]{64}")) return false;
  byte[] expected = new byte[32];
  for (int i = 0; i < expected.length; i++) {
   expected[i] = (byte) Integer.parseInt(expectedHex.substring(i * 2, i * 2 + 2), 16);
  }
  try {
   byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.toString().getBytes(StandardCharsets.UTF_8));
   return MessageDigest.isEqual(expected, digest);
  } catch (NoSuchAlgorithmException error) {
   throw new IllegalStateException("SHA-256 unavailable", error);
  }
 }
}
