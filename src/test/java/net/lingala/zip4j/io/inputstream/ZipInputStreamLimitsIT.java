package net.lingala.zip4j.io.inputstream;

import net.lingala.zip4j.exception.ZipException;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public class ZipInputStreamLimitsIT {

  @Test
  public void exactLimitsAllowEndOfEntryAndEmptyEntries() throws IOException {
    for (boolean stored : new boolean[] {true, false}) {
      try (ZipInputStream in = archive(stored, 2, 2, 0)) {
        in.setMaxEntryCount(3);
        in.setMaxUncompressedSizePerEntry(2);
        in.setMaxTotalUncompressedSize(4);

        for (int i = 0; i < 2; i++) {
          assertNotNull(in.getNextEntry());
          assertEquals(2, in.read(new byte[16]));
          assertEquals(-1, in.read());
        }
        assertNotNull(in.getNextEntry());
        assertEquals(-1, in.read());
        assertNull(in.getNextEntry());
      }
    }
  }

  @Test
  public void descriptorEntryCannotWriteBeyondBudgetIntoCallerBuffer() throws IOException {
    try (ZipInputStream in = archive(false, 5)) {
      in.setMaxUncompressedSizePerEntry(3);
      assertNotNull(in.getNextEntry());
      byte[] buffer = new byte[8];
      assertEquals(3, in.read(buffer, 1, 7));
      assertEquals(0, in.read(buffer, 0, 0));
      assertThrows(ZipException.class, () -> in.read(buffer, 4, 4));
      assertArrayEquals(new byte[] {0, 1, 1, 1, 0, 0, 0, 0}, buffer);
      assertThrows(ZipException.class, in::read);
      assertThrows(ZipException.class, () -> in.getNextEntry(null, false));
    }
  }

  @Test
  public void advancingChargesUnreadBytesToTheStreamLimit() throws IOException {
    try (ZipInputStream in = archive(false, 5, 3)) {
      in.setMaxTotalUncompressedSize(6);
      assertNotNull(in.getNextEntry());
      assertEquals(1, in.read());
      assertNotNull(in.getNextEntry());
      assertEquals(1, in.read(new byte[16]));
      assertThrows(ZipException.class, in::read);
    }
  }

  @Test
  public void explicitSkipAndSingleByteReadsShareTheSameBudget() throws IOException {
    try (ZipInputStream in = archive(false, 6)) {
      in.setMaxTotalUncompressedSize(5);
      assertNotNull(in.getNextEntry());
      assertEquals(4, in.skip(4));
      assertEquals(1, in.read());
      assertThrows(ZipException.class, in::read);
    }
  }

  @Test
  public void aShortenedReadStillChecksTheOriginalBufferRange() throws IOException {
    try (ZipInputStream in = archive(true, 2)) {
      in.setMaxUncompressedSizePerEntry(1);
      assertNotNull(in.getNextEntry());
      assertThrows(IndexOutOfBoundsException.class, () -> in.read(new byte[2], 1, 2));
      assertEquals(1, in.read());
    }
  }

  @Test
  public void advancingCannotSkipAnEntryOverItsLimit() throws IOException {
    try (ZipInputStream in = archive(true, 4, 1)) {
      in.setMaxUncompressedSizePerEntry(3);
      assertNotNull(in.getNextEntry());
      assertThrows(ZipException.class, in::getNextEntry);
    }
  }

  @Test
  public void countIncludesEmptyEntriesAndFailureIsTerminal() throws IOException {
    try (ZipInputStream in = archive(false, 0, 0)) {
      in.setMaxEntryCount(1);
      in.setMaxTotalUncompressedSize(0);
      assertNotNull(in.getNextEntry());
      assertThrows(ZipException.class, in::getNextEntry);
      assertThrows(ZipException.class, in::getNextEntry);
      assertThrows(ZipException.class, in::read);
    }
  }

  @Test
  public void limitsMustBeNonNegativeAndConfiguredBeforeReading() throws IOException {
    try (ZipInputStream in = archive(false, 1)) {
      assertThrows(IllegalArgumentException.class, () -> in.setMaxEntryCount(-1));
      assertThrows(IllegalArgumentException.class, () -> in.setMaxUncompressedSizePerEntry(-1));
      assertThrows(IllegalArgumentException.class, () -> in.setMaxTotalUncompressedSize(-1));
      in.setMaxEntryCount(0);
      assertThrows(ZipException.class, in::getNextEntry);
      assertThrows(IllegalStateException.class, () -> in.setMaxEntryCount(1));
    }
  }

  private ZipInputStream archive(boolean stored, int... sizes) throws IOException {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream out = new ZipOutputStream(bytes)) {
      for (int i = 0; i < sizes.length; i++) {
        byte[] data = new byte[sizes[i]];
        Arrays.fill(data, (byte) 1);
        ZipEntry entry = new ZipEntry("entry" + i);
        if (stored) {
          CRC32 crc = new CRC32();
          crc.update(data);
          entry.setMethod(ZipEntry.STORED);
          entry.setSize(data.length);
          entry.setCrc(crc.getValue());
        }
        out.putNextEntry(entry);
        out.write(data);
        out.closeEntry();
      }
    }
    return new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()));
  }
}
