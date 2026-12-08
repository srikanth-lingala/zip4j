package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Regression test for Finding 2 — Allocation DoS: {@code HeaderReader.readZip64EndCentralDirRec}
 * derived the zip64 "extensible data sector" size straight from the attacker-controlled
 * {@code sizeOfZip64EndCentralDirectoryRecord} field and did {@code new byte[(int) extDataSecSize]}
 * with no bound. A ~98-byte archive whose zip64 EOCD record claims a ~2&nbsp;GiB record size forces a
 * ~2&nbsp;GiB allocation and an {@link OutOfMemoryError} while merely reading the headers.
 *
 * <p>The fix bounds {@code extDataSecSize} against the bytes actually remaining in the file (and
 * against {@link Integer#MAX_VALUE}) before allocating, throwing a {@link ZipException} instead.
 * This test hand-crafts the minimal malicious zip64 tail and asserts that reading its headers is
 * rejected cheaply rather than attempting the outsized allocation.
 */
public class Zip64AllocationDosIT extends AbstractIT {

  // zip4j header signatures (little-endian on disk).
  private static final int SIG_ZIP64_EOCD_RECORD = 0x06064b50;
  private static final int SIG_ZIP64_EOCD_LOCATOR = 0x07064b50;
  private static final int SIG_EOCD = 0x06054b50;

  // 44 is HeaderReader's fixed-field size for the zip64 EOCD record; extDataSecSize is
  // sizeOfZip64EndCentralDirectoryRecord - 44. Claim ~2 GiB of extensible data sector.
  private static final long MALICIOUS_EXT_DATA_SEC_SIZE = 2_000_000_000L;

  @Test
  public void readingHeadersRejectsOversizedZip64ExtensibleDataSector() throws IOException {
    File maliciousZip = temporaryFolder.newFile("zip64-alloc-bomb.zip");
    Files.write(maliciousZip.toPath(), buildZip64AllocationBomb());

    // The whole archive is ~98 bytes; the unpatched code would try to allocate ~2 GiB here.
    try {
      new ZipFile(maliciousZip).getFileHeaders();
      fail("Expected ZipException: an oversized zip64 extensible data sector must be rejected");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("Invalid zip64 extensible data sector size");
    }
  }

  /**
   * Minimal malicious layout (all little-endian):
   * <pre>
   *   [0]  zip64 end of central directory record   (56 bytes)
   *   [56] zip64 end of central directory locator  (20 bytes)
   *   [76] end of central directory record         (22 bytes)
   * </pre>
   * The zip64 EOCD record claims a record size of {@code 44 + MALICIOUS_EXT_DATA_SEC_SIZE}, so
   * {@code extDataSecSize} vastly exceeds the ~42 bytes actually left in the file.
   */
  private byte[] buildZip64AllocationBomb() {
    ByteBuffer buf = ByteBuffer.allocate(98).order(ByteOrder.LITTLE_ENDIAN);

    // --- zip64 end of central directory record @0 (56 bytes) ---
    buf.putInt(0, SIG_ZIP64_EOCD_RECORD);
    buf.putLong(4, 44L + MALICIOUS_EXT_DATA_SEC_SIZE); // sizeOfZip64EndCentralDirectoryRecord
    buf.putShort(12, (short) 0);  // version made by
    buf.putShort(14, (short) 0);  // version needed to extract
    buf.putInt(16, 0);            // number of this disk
    buf.putInt(20, 0);            // number of the disk with the start of the central directory
    buf.putLong(24, 1L);          // total entries in the central directory on this disk
    buf.putLong(32, 1L);          // total entries in the central directory
    buf.putLong(40, 0L);          // size of the central directory
    buf.putLong(48, 0L);          // offset of start of central directory

    // --- zip64 end of central directory locator @56 (20 bytes) ---
    buf.putInt(56, SIG_ZIP64_EOCD_LOCATOR);
    buf.putInt(60, 0);            // number of the disk with the zip64 EOCD record
    buf.putLong(64, 0L);          // relative offset of the zip64 EOCD record (points at offset 0)
    buf.putInt(72, 1);            // total number of disks

    // --- end of central directory record @76 (22 bytes) ---
    buf.putInt(76, SIG_EOCD);
    buf.putShort(80, (short) 0);  // number of this disk
    buf.putShort(82, (short) 0);  // disk where central directory starts
    buf.putShort(84, (short) 1);  // entries on this disk (non-zero so header reading proceeds)
    buf.putShort(86, (short) 1);  // total entries
    buf.putInt(88, 0);            // size of central directory
    buf.putInt(92, 0);            // offset of start of central directory
    buf.putShort(96, (short) 0);  // comment length

    return buf.array();
  }
}
