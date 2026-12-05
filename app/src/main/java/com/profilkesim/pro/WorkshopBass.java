package com.profilkesim.pro;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

final class WorkshopBass {
 private static final int WINDOW_US = 50000;
 private static final int MAX_WINDOWS = 3600 * 4 * 20;

 private WorkshopBass() {}

 static byte[] analyze(File file) throws IOException {
  MediaExtractor extractor = new MediaExtractor();
  try {
   extractor.setDataSource(file.getAbsolutePath());
   for (int track = 0; track < extractor.getTrackCount(); track++) {
    MediaFormat format = extractor.getTrackFormat(track);
    String mime = format.getString(MediaFormat.KEY_MIME);
    if (mime == null || !mime.startsWith("audio/")) continue;
    extractor.selectTrack(track);
    MediaCodec decoder = MediaCodec.createDecoderByType(mime);
    try {
     decoder.configure(format, null, null, 0);
     decoder.start();
     return decode(extractor, decoder, format);
    } finally {
     decoder.release();
    }
   }
   return new byte[0];
  } finally {
   extractor.release();
  }
 }

 private static byte[] decode(MediaExtractor extractor, MediaCodec decoder, MediaFormat format) {
  Meter meter = new Meter();
  MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
  long lastProgress = SystemClock.elapsedRealtime();
  boolean inputDone = false;
  while (SystemClock.elapsedRealtime() - lastProgress < 5000 && meter.windows < MAX_WINDOWS) {
   if (!inputDone) {
    int input = decoder.dequeueInputBuffer(5000);
    if (input >= 0) {
     ByteBuffer buffer = decoder.getInputBuffer(input);
     long timestamp = extractor.getSampleTime();
     int size = extractor.readSampleData(buffer, 0);
     inputDone = size < 0;
     decoder.queueInputBuffer(input, 0, Math.max(size, 0), inputDone ? 0 : timestamp,
      inputDone ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
     if (!inputDone) extractor.advance();
     lastProgress = SystemClock.elapsedRealtime();
    }
   }
   int output = decoder.dequeueOutputBuffer(info, 5000);
   if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = decoder.getOutputFormat();
   if (output < 0) continue;
   ByteBuffer buffer = decoder.getOutputBuffer(output);
   if (buffer != null && info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
    buffer.position(info.offset);
    buffer.limit(info.offset + info.size);
    meter.read(buffer.order(ByteOrder.LITTLE_ENDIAN), format, info.presentationTimeUs);
   }
   decoder.releaseOutputBuffer(output, false);
   lastProgress = SystemClock.elapsedRealtime();
   if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return meter.result();
  }
  return meter.result();
 }

 private static final class Meter {
  private float[] peaks = new float[2048];
  private float low;
  private int windows;

  void read(ByteBuffer pcm, MediaFormat format, long timeUs) {
   int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
   int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
   int encoding = format.containsKey(MediaFormat.KEY_PCM_ENCODING)
    ? format.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
   if (rate <= 0 || channels <= 0) return;
   boolean floating = encoding == AudioFormat.ENCODING_PCM_FLOAT;
   if (!floating && encoding != AudioFormat.ENCODING_PCM_16BIT) return;
   int frameBytes = channels * (floating ? 4 : 2);
   float smoothing = (float) (1 - Math.exp(-2 * Math.PI * 125 / rate));
   for (long frame = 0; pcm.remaining() >= frameBytes; frame++) {
    long timestamp = Math.max(0, timeUs + frame * 1000000 / rate);
    int window = (int) (timestamp / WINDOW_US);
    if (window >= MAX_WINDOWS) {
     windows = MAX_WINDOWS;
     break;
    }
    float mono = 0;
    for (int channel = 0; channel < channels; channel++) {
     mono += floating ? pcm.getFloat() : pcm.getShort() / 32768f;
    }
    low += smoothing * (mono / channels - low);
    if (window >= peaks.length) peaks = Arrays.copyOf(peaks, Math.min(MAX_WINDOWS, Math.max(window + 1, peaks.length * 2)));
    peaks[window] = Math.max(peaks[window], Math.abs(low));
    windows = Math.max(windows, window + 1);
   }
  }

  byte[] result() {
   byte[] result = new byte[windows];
   float max = .02f;
   for (int i = 0; i < windows; i++) max = Math.max(max, peaks[i]);
   for (int i = 0; i < windows; i++) result[i] = (byte) Math.round(255 * Math.min(1, peaks[i] / (.78f * max)));
   return result;
  }
 }
}
