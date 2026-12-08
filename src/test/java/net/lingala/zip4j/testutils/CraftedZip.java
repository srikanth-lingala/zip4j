package net.lingala.zip4j.testutils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Builds zip files whose header values can differ from the actual data, to test handling of malicious archives.
 */
public class CraftedZip {

  public static final int STORE = 0;
  public static final int DEFLATE = 8;

  private final ByteArrayOutputStream localSection = new ByteArrayOutputStream();
  private final ByteArrayOutputStream centralDirectory = new ByteArrayOutputStream();
  private int numberOfEntries;

  /**
   * Appends a local file header with its data, and a central directory entry which declares the given sizes
   */
  public CraftedZip addEntry(String name, int method, byte[] content, long declaredCompressedSize,
                             long declaredUncompressedSize) throws IOException {
    int offset = localSection.size();
    byte[] data = method == DEFLATE ? deflate(content) : content;
    localSection.write(localRecord(name, method, content, data.length, declaredUncompressedSize));
    localSection.write(data);
    return addCentralEntry(name, method, content, declaredCompressedSize, declaredUncompressedSize, offset);
  }

  /**
   * Adds only a central directory entry, pointing at data which is already part of another entry
   */
  public CraftedZip addCentralEntry(String name, int method, byte[] content, long compressedSize,
                                    long uncompressedSize, long offset) throws IOException {
    byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
    writeInt(centralDirectory, 0x02014b50L);
    writeShort(centralDirectory, 20);
    writeShort(centralDirectory, 20);
    writeShort(centralDirectory, 0);
    writeShort(centralDirectory, method);
    writeInt(centralDirectory, 0);
    writeInt(centralDirectory, crc(content));
    writeInt(centralDirectory, compressedSize);
    writeInt(centralDirectory, uncompressedSize);
    writeShort(centralDirectory, nameBytes.length);
    writeShort(centralDirectory, 0);
    writeShort(centralDirectory, 0);
    writeShort(centralDirectory, 0);
    writeShort(centralDirectory, 0);
    writeInt(centralDirectory, 0);
    writeInt(centralDirectory, offset);
    centralDirectory.write(nameBytes);
    numberOfEntries++;
    return this;
  }

  public File writeTo(File file) throws IOException {
    try (OutputStream outputStream = new FileOutputStream(file)) {
      localSection.writeTo(outputStream);
      centralDirectory.writeTo(outputStream);
      writeInt(outputStream, 0x06054b50L);
      writeShort(outputStream, 0);
      writeShort(outputStream, 0);
      writeShort(outputStream, numberOfEntries);
      writeShort(outputStream, numberOfEntries);
      writeInt(outputStream, centralDirectory.size());
      writeInt(outputStream, localSection.size());
      writeShort(outputStream, 0);
    }
    return file;
  }

  public static byte[] localRecord(String name, int method, byte[] content, long compressedSize,
                                   long uncompressedSize) throws IOException {
    byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
    writeInt(outputStream, 0x04034b50L);
    writeShort(outputStream, 20);
    writeShort(outputStream, 0);
    writeShort(outputStream, method);
    writeInt(outputStream, 0);
    writeInt(outputStream, crc(content));
    writeInt(outputStream, compressedSize);
    writeInt(outputStream, uncompressedSize);
    writeShort(outputStream, nameBytes.length);
    writeShort(outputStream, 0);
    outputStream.write(nameBytes);
    return outputStream.toByteArray();
  }

  private static long crc(byte[] content) {
    CRC32 crc32 = new CRC32();
    crc32.update(content);
    return crc32.getValue();
  }

  private static byte[] deflate(byte[] content) {
    Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
    deflater.setInput(content);
    deflater.finish();
    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
    byte[] buffer = new byte[4096];
    while (!deflater.finished()) {
      outputStream.write(buffer, 0, deflater.deflate(buffer));
    }
    deflater.end();
    return outputStream.toByteArray();
  }

  private static void writeShort(OutputStream outputStream, int value) throws IOException {
    outputStream.write(value & 0xff);
    outputStream.write((value >>> 8) & 0xff);
  }

  private static void writeInt(OutputStream outputStream, long value) throws IOException {
    writeShort(outputStream, (int) (value & 0xffff));
    writeShort(outputStream, (int) ((value >>> 16) & 0xffff));
  }
}
