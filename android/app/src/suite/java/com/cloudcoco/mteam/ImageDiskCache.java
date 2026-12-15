package com.cloudcoco.mteam;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Private, bounded original-image cache; concurrent requests for one URL share one read. */
final class ImageDiskCache {
  private static ImageDiskCache shared;
  static synchronized ImageDiskCache shared(android.content.Context context) {
    if (shared == null) shared = new ImageDiskCache(new File(context.getApplicationContext().getCacheDir(), "mteam-images-v1"), 64L * 1024 * 1024);
    return shared;
  }
  final File directory;
  private final long budget;
  private volatile long generation;
  synchronized long size(){long n=0;File[] files=directory.listFiles();if(files!=null)for(File f:files)if(f.isFile())n+=f.length();return n;}
  synchronized void clear(){generation++;File[] files=directory.listFiles();if(files!=null)for(File f:files)if(f.isFile())f.delete();}
  synchronized void invalidate(String origin,String url){new File(directory,hash(origin+"\n"+url)).delete();}

  private final ConcurrentHashMap<String, FutureTask<SecureImageLoader.ImageData>> pending = new ConcurrentHashMap<>();
  ImageDiskCache(File directory, long budget) { this.directory = directory; this.budget = budget; }

  SecureImageLoader.ImageData load(String origin, String url, Callable<SecureImageLoader.ImageData> fetch) throws IOException {
    // Validate even disk hits; a changed NAS origin must never become an allowed image origin.
    if (!TransportPolicy.richImageUrl(origin, url)) throw new IOException("图片地址不受支持");
    String key = hash(origin + "\n" + url);
    final long token=generation;
    FutureTask<SecureImageLoader.ImageData> task = new FutureTask<>(() -> {
      SecureImageLoader.ImageData cached = read(key);
      if (cached != null) return cached;
      SecureImageLoader.ImageData data = fetch.call();
      if (!Thread.currentThread().isInterrupted()) write(key, data,token);
      return data;
    });
    FutureTask<SecureImageLoader.ImageData> existing = pending.putIfAbsent(key, task);
    boolean owner = existing == null;
    if (!owner) task = existing;
    try {
      if (owner) task.run();
      return task.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt(); throw new IOException("图片加载已取消", e);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof IOException) throw (IOException)e.getCause();
      throw new IOException("图片加载失败", e.getCause());
    } finally { if (owner) pending.remove(key, task); }
  }

  private synchronized SecureImageLoader.ImageData read(String key) {
    File file = new File(directory, key);
    if (!file.isFile()) return null;
    try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
      if (in.readInt() != 0x494D4731) throw new IOException();
      long expiry = in.readLong(); String mime = in.readUTF(); int size = in.readInt();
      if (expiry <= System.currentTimeMillis() || !TransportPolicy.richImageMime(mime)
          || size <= 0 || size > 8_000_000 || file.length() > 8_001_024) throw new IOException();
      byte[] data = new byte[size]; in.readFully(data);
      if (in.read() != -1) throw new IOException();
      file.setLastModified(System.currentTimeMillis());
      return new SecureImageLoader.ImageData(mime, data, expiry);
    } catch (IOException e) { file.delete(); return null; }
  }

  private synchronized void write(String key, SecureImageLoader.ImageData data,long token) {
    if(token!=generation)return;
    if (data.expiresAt <= System.currentTimeMillis() || data.bytes.length > 8_000_000
        || data.bytes.length + 1024 > budget || !TransportPolicy.richImageMime(data.mime)) return;
    File temp = null;
    try {
      if (!directory.isDirectory() && !directory.mkdirs()) return;
      temp = File.createTempFile("image-", ".tmp", directory);
      try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))) {
        out.writeInt(0x494D4731); out.writeLong(data.expiresAt); out.writeUTF(data.mime);
        out.writeInt(data.bytes.length); out.write(data.bytes);
      }
      Files.move(temp.toPath(), new File(directory, key).toPath(), StandardCopyOption.REPLACE_EXISTING);
      File[] files = directory.listFiles(); if (files == null) return;
      Arrays.sort(files, Comparator.comparingLong(File::lastModified));
      long size = 0; for (File file : files) size += file.length();
      for (File file : files) { if (size <= budget) break; long length = file.length(); if (file.delete()) size -= length; }
    } catch (IOException ignored) { /* Storage failure must not hide a successfully downloaded image. */ }
    finally { if (temp != null) temp.delete(); }
  }
  private static String hash(String value) {
    try {
      byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder out = new StringBuilder(); for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255)); return out.toString();
    } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
}
