package net.lingala.zip4j.headers;

import net.lingala.zip4j.AbstractIT;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.io.inputstream.ZipInputStream;
import net.lingala.zip4j.io.outputstream.SplitOutputStream;
import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.ExtraDataRecord;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.LocalFileHeader;
import net.lingala.zip4j.model.ZipModel;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import net.lingala.zip4j.model.enums.RandomAccessFileMode;
import net.lingala.zip4j.util.InternalZipConstants;
import net.lingala.zip4j.util.RawIO;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static net.lingala.zip4j.util.InternalZipConstants.MAX_EXTRA_DATA_RECORDS_PER_ENTRY;
import static net.lingala.zip4j.util.InternalZipConstants.ZIP_64_SIZE_LIMIT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Tests for the CWE-770 allocation DoS mitigations added to HeaderReader.
 *
 * Group A tests exercise the basic mitigations: entry-count validation
 * against file size and the per-entry extra-data-record cap.
 *
 * Group B tests are regression tests for defects found during review of
 * an earlier approach that used a global record-count cap. That cap
 * silently dropped critical metadata (Zip64 extended info) and leaked
 * its counter across entries on the streaming path. The byte-budget
 * approach replaced it specifically to keep these tests green.
 */
public class HeaderReaderLimitsIT extends AbstractIT {

  private static final String FILE_NAME_PREFIX = "ENTRY_";

  private FileHeaderFactory fileHeaderFactory = new FileHeaderFactory();
  private HeaderReader headerReader = new HeaderReader();
  private HeaderWriter headerWriter = new HeaderWriter();
  private RawIO rawIO = new RawIO();

  // -----------------------------------------------------------------------
  // Group A: Basic mitigations (should PASS)
  // -----------------------------------------------------------------------

  /**
   * A crafted EOCD that claims far more central-directory entries than the
   * file could possibly hold should be rejected by the new entry-count
   * validation.
   */
  @Test
  public void entryCountExceedingFileSizeThrowsException() throws IOException {
    // Write a valid 1-entry ZIP header file
    ZipModel zipModel = generateZipModel(1);
    File headersFile = writeZipHeaders(zipModel);

    // Patch the EOCD to claim 60000 entries. The EOCD signature is at the
    // end of the file; the two entry-count fields (on-disk and total) are
    // at offsets +8 and +10 from the signature.
    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.WRITE.getValue())) {
      long eocdOffset = locateEocdSignature(raf);

      // Overwrite "entries on this disk" (offset +8) and "total entries" (offset +10)
      raf.seek(eocdOffset + 8);
      writeShortLE(raf, 60000);
      writeShortLE(raf, 60000);
    }

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(raf, buildDefaultConfig());
      fail("Should have thrown ZipException for inflated entry count");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("Invalid number of central directory entries");
    }
  }

  /**
   * A single entry whose extra field contains more than
   * MAX_EXTRA_DATA_RECORDS_PER_ENTRY small records should be capped.
   */
  @Test
  public void perEntryExtraDataRecordCapIsEnforced() throws IOException {
    int recordCount = MAX_EXTRA_DATA_RECORDS_PER_ENTRY + 44; // 300

    ZipModel zipModel = generateZipModel(1);
    FileHeader fileHeader = zipModel.getCentralDirectory().getFileHeaders().get(0);

    // Attach extra data records with arbitrary headers (not Zip64/AES so the
    // writer serialises them via writeRemainingExtraDataRecordsIfPresent)
    List<ExtraDataRecord> records = new ArrayList<>();
    for (int i = 0; i < recordCount; i++) {
      ExtraDataRecord r = new ExtraDataRecord();
      // Use header values 0x1000..0x112B (avoids Zip64 0x0001 and AES 0x9901)
      r.setHeader(0x1000 + i);
      r.setSizeOfData(1);
      r.setData(new byte[]{(byte) i});
      records.add(r);
    }
    fileHeader.setExtraDataRecords(records);

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      List<ExtraDataRecord> parsed = readModel.getCentralDirectory().getFileHeaders().get(0).getExtraDataRecords();

      assertThat(parsed).isNotNull();
      assertThat(parsed.size()).isLessThanOrEqualTo(MAX_EXTRA_DATA_RECORDS_PER_ENTRY);
    }
  }

  /**
   * Exactly MAX_EXTRA_DATA_RECORDS_PER_ENTRY (256) records should all be
   * preserved, while 257 records should be capped at 256. This catches
   * off-by-one errors in the >= boundary check.
   */
  @Test
  public void exactlyMaxRecordsPerEntryArePreserved() throws IOException {
    // First: exactly 256 records — all should survive
    ZipModel zipModel256 = generateZipModel(1);
    FileHeader fh256 = zipModel256.getCentralDirectory().getFileHeaders().get(0);
    List<ExtraDataRecord> records256 = new ArrayList<>();
    for (int i = 0; i < MAX_EXTRA_DATA_RECORDS_PER_ENTRY; i++) {
      ExtraDataRecord r = new ExtraDataRecord();
      r.setHeader(0x1000 + i);
      r.setSizeOfData(1);
      r.setData(new byte[]{(byte) i});
      records256.add(r);
    }
    fh256.setExtraDataRecords(records256);
    File file256 = writeZipHeaders(zipModel256);

    try (RandomAccessFile raf = new RandomAccessFile(file256, RandomAccessFileMode.READ.getValue())) {
      ZipModel read256 = headerReader.readAllHeaders(raf, buildDefaultConfig());
      List<ExtraDataRecord> parsed256 = read256.getCentralDirectory().getFileHeaders().get(0).getExtraDataRecords();
      assertThat(parsed256).isNotNull();
      assertThat(parsed256.size()).isEqualTo(MAX_EXTRA_DATA_RECORDS_PER_ENTRY);
    }

    // Second: 257 records — should be capped at exactly 256
    ZipModel zipModel257 = generateZipModel(1);
    FileHeader fh257 = zipModel257.getCentralDirectory().getFileHeaders().get(0);
    List<ExtraDataRecord> records257 = new ArrayList<>();
    for (int i = 0; i < MAX_EXTRA_DATA_RECORDS_PER_ENTRY + 1; i++) {
      ExtraDataRecord r = new ExtraDataRecord();
      r.setHeader(0x1000 + i);
      r.setSizeOfData(1);
      r.setData(new byte[]{(byte) i});
      records257.add(r);
    }
    fh257.setExtraDataRecords(records257);
    File file257 = writeZipHeaders(zipModel257);

    try (RandomAccessFile raf = new RandomAccessFile(file257, RandomAccessFileMode.READ.getValue())) {
      ZipModel read257 = headerReader.readAllHeaders(raf, buildDefaultConfig());
      List<ExtraDataRecord> parsed257 = read257.getCentralDirectory().getFileHeaders().get(0).getExtraDataRecords();
      assertThat(parsed257).isNotNull();
      assertThat(parsed257.size()).isEqualTo(MAX_EXTRA_DATA_RECORDS_PER_ENTRY);
    }
  }

  /**
   * The cumulative extra-field byte budget must reject archives whose total
   * extra field data exceeds the configured limit. Set the system property
   * to a low value and verify that a ZIP with enough extra field data
   * triggers the expected ZipException.
   */
  @Test
  public void byteBudgetEnforcementThrowsException() throws IOException {
    String previous = System.getProperty("zip4j.maxTotalExtraFieldSize");
    try {
      // Budget of 1000 bytes — 2 entries each with 5 records (5 bytes each = 25 bytes
      // per entry's extra field) won't trigger it, but 100 entries will (100 * 25 = 2500 > 1000).
      System.setProperty("zip4j.maxTotalExtraFieldSize", "1000");

      int recordsPerEntry = 5;
      int entryCount = 100;

      ZipModel zipModel = generateZipModel(entryCount);
      for (FileHeader fh : zipModel.getCentralDirectory().getFileHeaders()) {
        List<ExtraDataRecord> records = new ArrayList<>();
        for (int i = 0; i < recordsPerEntry; i++) {
          ExtraDataRecord r = new ExtraDataRecord();
          r.setHeader(0x1000 + i);
          r.setSizeOfData(1);
          r.setData(new byte[]{0});
          records.add(r);
        }
        fh.setExtraDataRecords(records);
      }

      File headersFile = writeZipHeaders(zipModel);

      try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
        headerReader.readAllHeaders(raf, buildDefaultConfig());
        fail("Should have thrown ZipException for exceeding byte budget");
      } catch (ZipException e) {
        assertThat(e.getMessage()).contains("exceeds the allowed budget");
      }
    } finally {
      if (previous != null) {
        System.setProperty("zip4j.maxTotalExtraFieldSize", previous);
      } else {
        System.clearProperty("zip4j.maxTotalExtraFieldSize");
      }
    }
  }

  /**
   * A valid system property value should be respected: an archive that fits
   * within a generous custom budget should parse successfully.
   */
  @Test
  public void systemPropertyOverrideIsRespected() throws IOException {
    String previous = System.getProperty("zip4j.maxTotalExtraFieldSize");
    try {
      // Set a budget large enough to hold the test archive
      System.setProperty("zip4j.maxTotalExtraFieldSize", "999999");

      ZipModel zipModel = generateZipModel(1);
      FileHeader fh = zipModel.getCentralDirectory().getFileHeaders().get(0);
      List<ExtraDataRecord> records = new ArrayList<>();
      ExtraDataRecord r = new ExtraDataRecord();
      r.setHeader(0x1000);
      r.setSizeOfData(1);
      r.setData(new byte[]{0});
      records.add(r);
      fh.setExtraDataRecords(records);

      File headersFile = writeZipHeaders(zipModel);

      try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
        ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
        assertThat(readModel.getCentralDirectory().getFileHeaders()).hasSize(1);
      }
    } finally {
      if (previous != null) {
        System.setProperty("zip4j.maxTotalExtraFieldSize", previous);
      } else {
        System.clearProperty("zip4j.maxTotalExtraFieldSize");
      }
    }
  }

  /**
   * Invalid system property values (non-numeric, zero, negative) should
   * fall back to the default budget without error.
   */
  @Test
  public void invalidSystemPropertyFallsBackToDefault() throws IOException {
    String previous = System.getProperty("zip4j.maxTotalExtraFieldSize");
    try {
      System.setProperty("zip4j.maxTotalExtraFieldSize", "notanumber");

      ZipModel zipModel = generateZipModel(1);
      File headersFile = writeZipHeaders(zipModel);

      try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
        ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
        assertThat(readModel.getCentralDirectory().getFileHeaders()).hasSize(1);
      }
    } finally {
      if (previous != null) {
        System.setProperty("zip4j.maxTotalExtraFieldSize", previous);
      } else {
        System.clearProperty("zip4j.maxTotalExtraFieldSize");
      }
    }
  }

  // -----------------------------------------------------------------------
  // Group B: Regression tests for the global-record-count-cap defects.
  // An earlier mitigation used a global counter that silently dropped
  // Zip64/AES metadata and leaked across the streaming path.  These
  // tests ensure the byte-budget replacement does not regress.
  // -----------------------------------------------------------------------

  /**
   * When enough entries accumulate small extra data records, later entries'
   * Zip64 extended-info records must not be silently dropped. If they are,
   * those entries keep the 0xFFFFFFFF sentinel size instead of the real
   * value -- silent data corruption.
   *
   * This test constructs entries that each carry enough filler extra-data
   * records to exceed the 65536 global budget, with the last entry requiring
   * Zip64 extended info. If the patch is correct, the last entry's
   * uncompressed size should be the real value; if the global cap silently
   * drops the Zip64 record, it will be ZIP_64_SIZE_LIMIT (0xFFFFFFFF).
   */
  @Test
  public void globalCapDoesNotDropZip64ExtendedInfo() throws IOException {
    // Use 258 entries with 255 filler records each = 65790 total records
    // from the first 258 entries, then the 259th entry has Zip64-requiring
    // sizes. The Zip64 extended-info must survive regardless of how many
    // filler records preceded it.
    int fillerEntryCount = 258;
    int fillerRecordsPerEntry = 255;
    long realSize = ZIP_64_SIZE_LIMIT + 1;

    ZipModel zipModel = generateZipModel(fillerEntryCount + 1);
    List<FileHeader> fileHeaders = zipModel.getCentralDirectory().getFileHeaders();

    // Attach filler extra data records to the first N entries
    for (int e = 0; e < fillerEntryCount; e++) {
      List<ExtraDataRecord> records = new ArrayList<>();
      for (int i = 0; i < fillerRecordsPerEntry; i++) {
        ExtraDataRecord r = new ExtraDataRecord();
        r.setHeader(0x1000 + i);
        r.setSizeOfData(1);
        r.setData(new byte[]{0});
        records.add(r);
      }
      fileHeaders.get(e).setExtraDataRecords(records);
    }

    // The last entry requires Zip64: sizes exceed the 32-bit limit
    FileHeader lastHeader = fileHeaders.get(fillerEntryCount);
    lastHeader.setCompressedSize(realSize);
    lastHeader.setUncompressedSize(realSize);

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      FileHeader readLast = readModel.getCentralDirectory().getFileHeaders().get(fillerEntryCount);

      // The real uncompressed size should be preserved via the Zip64
      // extended-info record. If the global cap dropped it, this value
      // will be ZIP_64_SIZE_LIMIT (the raw 32-bit sentinel 0xFFFFFFFF).
      assertThat(readLast.getUncompressedSize())
          .as("Zip64 extended info should not be silently dropped by the global extra-data-record cap")
          .isEqualTo(realSize);
    }
  }

  /**
   * On the streaming (ZipInputStream) path, the HeaderReader's
   * totalExtraDataRecordCount field should be scoped per entry (or at least
   * reset between entries), since this path retains only one header at a
   * time and is not subject to the cumulative-retention amplification.
   *
   * This test writes local file headers with extra data records and streams
   * them through a ZipInputStream. If the counter is never reset, later
   * entries will silently lose their extra data.
   */
  @Test
  public void streamingPathResetsExtraDataCounterPerEntry() throws IOException {
    // Build a stream of local file headers, each with a few extra data
    // records. Use enough entries (13109) that a leaked cross-entry counter
    // would exhaust any reasonable cap. With 5 records per entry, the
    // cumulative count would reach 65545.
    int recordsPerEntry = 5;
    int entryCount = (65536 / recordsPerEntry) + 2;

    ByteArrayOutputStream baos = new ByteArrayOutputStream();

    for (int e = 0; e < entryCount; e++) {
      writeLocalFileHeaderWithExtraRecords(baos, "entry_" + e + ".txt", recordsPerEntry);
    }

    // After all local file headers, write an EOCD signature so the stream
    // knows there are no more entries (ZipInputStream looks for this).
    // Actually, ZipInputStream returns null from getNextEntry when it
    // cannot read a valid local file header signature, so we don't
    // strictly need an EOCD -- just let it hit EOF.

    byte[] zipBytes = baos.toByteArray();
    int lastEntryWithRecords = 0;

    try (ZipInputStream zis = new ZipInputStream(
        new ByteArrayInputStream(zipBytes), InternalZipConstants.CHARSET_UTF_8)) {

      for (int e = 0; e < entryCount; e++) {
        LocalFileHeader lfh = zis.getNextEntry();
        if (lfh == null) {
          break;
        }
        // Read and discard the entry data so ZipInputStream advances
        while (zis.read() != -1) {
          // drain
        }

        if (lfh.getExtraDataRecords() != null && lfh.getExtraDataRecords().size() > 0) {
          lastEntryWithRecords = e;
        }
      }
    }

    // If the counter resets per entry (correct behavior), every entry
    // should have its extra data records parsed, so lastEntryWithRecords
    // should be entryCount - 1. If the counter never resets, entries past
    // index ~13107 will have their records silently dropped.
    assertThat(lastEntryWithRecords)
        .as("Streaming path should not accumulate extra-data-record counter across entries")
        .isEqualTo(entryCount - 1);
  }

  @Test
  public void entryCountCheckDoesNotRejectNumberedSplitArchives() throws IOException {
    int entryCount = 500;
    File zip = temporaryFolder.newFile("whole.zip");
    try (ZipOutputStream outputStream = new ZipOutputStream(new FileOutputStream(zip))) {
      for (int i = 0; i < entryCount; i++) {
        ZipParameters zipParameters = new ZipParameters();
        zipParameters.setFileNameInZip(FILE_NAME_PREFIX + i);
        outputStream.putNextEntry(zipParameters);
        outputStream.closeEntry();
      }
    }

    byte[] bytes = Files.readAllBytes(zip.toPath());
    int partLength = (bytes.length + 1) / 2;
    File firstPart = temporaryFolder.newFile("split.zip.001");
    File secondPart = temporaryFolder.newFile("split.zip.002");
    Files.write(firstPart.toPath(), Arrays.copyOfRange(bytes, 0, partLength));
    Files.write(secondPart.toPath(), Arrays.copyOfRange(bytes, partLength, bytes.length));

    assertThat(new net.lingala.zip4j.ZipFile(firstPart).getFileHeaders()).hasSize(entryCount);
  }

  // -----------------------------------------------------------------------
  // Truncated Zip64 extra fields must fail with ZipException, not AIOOBE
  // -----------------------------------------------------------------------

  @Test
  public void truncatedZip64DiskStartNumberThrowsZipException() throws IOException {
    for (int remaining = 1; remaining <= 3; remaining++) {
      // Disk start number only, at counter = 0
      assertCentralDirectoryZipException(0x08, new byte[remaining],
          "disk-start-alone-" + remaining, "disk start number");
      // Disk start number preceded by a complete 8-byte uncompressed size, at counter = 8
      byte[] prefixed = new byte[8 + remaining];
      assertCentralDirectoryZipException(0x09, prefixed,
          "disk-start-after-uncompressed-" + remaining, "disk start number");
    }
  }

  @Test
  public void truncatedZip64SizeAndOffsetFieldsThrowZipException() throws IOException {
    for (int remaining = 1; remaining <= 7; remaining++) {
      assertCentralDirectoryZipException(0x01, new byte[remaining],
          "uncompressed-size-alone-" + remaining, "uncompressed size");
      assertCentralDirectoryZipException(0x02, new byte[remaining],
          "compressed-size-alone-" + remaining, "compressed size");
      assertCentralDirectoryZipException(0x04, new byte[remaining],
          "local-header-offset-alone-" + remaining, "offset of local file header");

      byte[] afterUncompressed = new byte[8 + remaining];
      assertCentralDirectoryZipException(0x03, afterUncompressed,
          "compressed-size-after-uncompressed-" + remaining, "compressed size");

      byte[] afterSizes = new byte[16 + remaining];
      assertCentralDirectoryZipException(0x07, afterSizes,
          "local-header-offset-after-sizes-" + remaining, "offset of local file header");
    }
  }

  @Test
  public void truncatedZip64LocalFileHeaderFieldsThrowZipException() throws IOException {
    for (int remaining = 1; remaining <= 7; remaining++) {
      assertLocalHeaderZipException(0x01, new byte[remaining],
          "local-uncompressed-size-alone-" + remaining, "uncompressed size");
      assertLocalHeaderZipException(0x02, new byte[remaining],
          "local-compressed-size-alone-" + remaining, "compressed size");

      byte[] afterUncompressed = new byte[8 + remaining];
      assertLocalHeaderZipException(0x03, afterUncompressed,
          "local-compressed-size-after-uncompressed-" + remaining, "compressed size");
    }
  }

  @Test
  public void completeOrOmittedZip64TrailingFieldsAreStillAccepted() throws IOException {
    // All three 8-byte size and offset fields complete
    byte[] allSizesZip = buildZipWithZip64Field(0x07, new byte[24]);
    File allSizesFile = temporaryFolder.newFile("complete-size-and-offset-fields.zip");
    Files.write(allSizesFile.toPath(), allSizesZip);
    assertThat(new ZipFile(allSizesFile).getFileHeaders()).hasSize(1);

    // 4-byte disk start number followed by nothing else
    byte[] diskStartZip = buildZipWithZip64Field(0x08, new byte[4]);
    File diskStartFile = temporaryFolder.newFile("complete-disk-start.zip");
    Files.write(diskStartFile.toPath(), diskStartZip);
    assertThat(new ZipFile(diskStartFile).getFileHeaders()).hasSize(1);

    // Uncompressed size present, disk start number omitted (zero bytes remaining for it)
    ByteBuffer uncompOnly = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(0L);
    byte[] uncompOnlyZip = buildZipWithZip64Field(0x09, uncompOnly.array());
    File uncompOnlyFile = temporaryFolder.newFile("omitted-trailing-fields.zip");
    Files.write(uncompOnlyFile.toPath(), uncompOnlyZip);
    assertThat(new ZipFile(uncompOnlyFile).getFileHeaders()).hasSize(1);

    // Complete 16-byte local file header fields
    byte[] localHeader = buildLocalHeaderWithZip64Field(0x03, new byte[16]);
    LocalFileHeader parsed = headerReader.readLocalFileHeader(
        new ByteArrayInputStream(localHeader), InternalZipConstants.CHARSET_UTF_8);
    assertThat(parsed.getCompressedSize()).isZero();
    assertThat(parsed.getUncompressedSize()).isZero();
  }

  private void assertCentralDirectoryZipException(int zip64Mask, byte[] extraPayload, String fileName,
                                                  String expectedMessage) throws IOException {
    byte[] zip = buildZipWithZip64Field(zip64Mask, extraPayload);
    File zipFile = temporaryFolder.newFile(fileName + ".zip");
    Files.write(zipFile.toPath(), zip);

    try {
      new ZipFile(zipFile).getFileHeaders();
      fail("Expected ZipException for incomplete ZIP64 extra field: " + fileName);
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains(expectedMessage);
    }
  }

  private void assertLocalHeaderZipException(int zip64Mask, byte[] extraPayload, String fileName,
                                             String expectedMessage) throws IOException {
    byte[] localHeader = buildLocalHeaderWithZip64Field(zip64Mask, extraPayload);

    try {
      headerReader.readLocalFileHeader(new ByteArrayInputStream(localHeader), InternalZipConstants.CHARSET_UTF_8);
      fail("Expected ZipException for incomplete local file header ZIP64 extra field: " + fileName);
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains(expectedMessage);
    }
  }

  /**
   * Build a minimal 1-entry zip whose central directory entry has a ZIP64 extra
   * field with the given sentinel fields set to 0xFFFF/0xFFFFFFFF and the given
   * raw payload bytes. Bit 0 = uncompressed size, bit 1 = compressed size,
   * bit 2 = local header offset, bit 3 = disk number start.
   */
  private byte[] buildZipWithZip64Field(int zip64Mask, byte[] extraPayload) {
    ByteBuffer b = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
    b.putInt(0x04034b50) // local file header signature
        .putShort((short) 45) // version needed
        .putShort((short) 0) // general purpose flag
        .putShort((short) 0) // compression method
        .putInt(0) // last mod time and date
        .putInt(0) // crc-32
        .putInt(0) // compressed size
        .putInt(0) // uncompressed size
        .putShort((short) 1) // file name length
        .putShort((short) 0) // extra field length
        .put((byte) 'a');

    int cdStart = b.position();
    b.putInt(0x02014b50) // central directory signature
        .putShort((short) 45) // version made by
        .putShort((short) 45) // version needed
        .putShort((short) 0) // general purpose flag
        .putShort((short) 0) // compression method
        .putInt(0) // last mod time and date
        .putInt(0) // crc-32
        .putInt((zip64Mask & 0x02) != 0 ? (int) ZIP_64_SIZE_LIMIT : 0) // compressed size
        .putInt((zip64Mask & 0x01) != 0 ? (int) ZIP_64_SIZE_LIMIT : 0) // uncompressed size
        .putShort((short) 1) // file name length
        .putShort((short) (4 + extraPayload.length)) // extra field length
        .putShort((short) 0) // file comment length
        .putShort((short) ((zip64Mask & 0x08) != 0 ? 0xffff : 0)) // disk number start
        .putShort((short) 0) // internal file attributes
        .putInt(0) // external file attributes
        .putInt((zip64Mask & 0x04) != 0 ? (int) ZIP_64_SIZE_LIMIT : 0) // offset of local header
        .put((byte) 'a');
    b.putShort((short) 0x0001).putShort((short) extraPayload.length).put(extraPayload);
    int cdSize = b.position() - cdStart;

    b.putInt(0x06054b50) // end of central directory signature
        .putShort((short) 0).putShort((short) 0)
        .putShort((short) 1).putShort((short) 1)
        .putInt(cdSize).putInt(cdStart).putShort((short) 0);
    byte[] result = new byte[b.position()];
    b.flip();
    b.get(result);
    return result;
  }

  /**
   * Build a minimal local file header with a ZIP64 extra field and the given
   * raw payload bytes. Bit 0 = uncompressed size, bit 1 = compressed size.
   */
  private byte[] buildLocalHeaderWithZip64Field(int zip64Mask, byte[] extraPayload) {
    ByteBuffer b = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
    b.putInt(0x04034b50) // local file header signature
        .putShort((short) 45) // version needed
        .putShort((short) 0) // general purpose flag
        .putShort((short) 0) // compression method
        .putInt(0) // last mod time and date
        .putInt(0) // crc-32
        .putInt((zip64Mask & 0x02) != 0 ? (int) ZIP_64_SIZE_LIMIT : 0) // compressed size
        .putInt((zip64Mask & 0x01) != 0 ? (int) ZIP_64_SIZE_LIMIT : 0) // uncompressed size
        .putShort((short) 1) // file name length
        .putShort((short) (4 + extraPayload.length)) // extra field length
        .put((byte) 'a');
    b.putShort((short) 0x0001).putShort((short) extraPayload.length).put(extraPayload);
    byte[] result = new byte[b.position()];
    b.flip();
    b.get(result);
    return result;
  }

  // -----------------------------------------------------------------------
  // Helpers
  // -----------------------------------------------------------------------

  private ZipModel generateZipModel(int numberOfEntries) throws ZipException {
    ZipParameters zipParameters = new ZipParameters();
    ZipModel zipModel = new ZipModel();
    List<FileHeader> fileHeaders = new ArrayList<>();
    for (int i = 0; i < numberOfEntries; i++) {
      zipParameters.setFileNameInZip(FILE_NAME_PREFIX + i);
      FileHeader fh = fileHeaderFactory.generateFileHeader(
          zipParameters, false, 0, InternalZipConstants.CHARSET_UTF_8, rawIO);
      // Assign a distinct local-header offset per entry. generateFileHeader
      // leaves this at 0, so multi-entry models would otherwise trip the
      // duplicate-offset guard (Finding 4) once this test class is composed
      // with that fix into the cumulative.
      fh.setOffsetLocalHeader(i);
      fileHeaders.add(fh);
    }
    zipModel.getCentralDirectory().setFileHeaders(fileHeaders);
    return zipModel;
  }

  private File writeZipHeaders(ZipModel zipModel) throws IOException {
    File headersFile = temporaryFolder.newFile();
    try (SplitOutputStream splitOutputStream = new SplitOutputStream(headersFile)) {
      headerWriter.finalizeZipFile(zipModel, splitOutputStream, InternalZipConstants.CHARSET_UTF_8);
      return headersFile;
    }
  }

  /**
   * Scan backwards from the end of the file to find the EOCD signature
   * (0x06054b50).
   */
  private long locateEocdSignature(RandomAccessFile raf) throws IOException {
    long fileSize = raf.length();
    for (long pos = fileSize - InternalZipConstants.ENDHDR; pos >= 0; pos--) {
      raf.seek(pos);
      if (rawIO.readIntLittleEndian(raf) == (int) HeaderSignature.END_OF_CENTRAL_DIRECTORY.getValue()) {
        return pos;
      }
    }
    throw new IOException("EOCD signature not found");
  }

  /**
   * Write a minimal local file header followed by zero-length compressed
   * data, with the specified number of extra data records attached.
   * Each record uses a distinct header in the 0x1000+ range and 1 byte of data.
   */
  private void writeLocalFileHeaderWithExtraRecords(ByteArrayOutputStream out,
                                                     String fileName, int recordCount) throws IOException {
    byte[] fileNameBytes = fileName.getBytes(InternalZipConstants.CHARSET_UTF_8);

    // Build the extra field bytes: for each record, 2 bytes header + 2 bytes size + data
    ByteArrayOutputStream extraBuf = new ByteArrayOutputStream();
    for (int i = 0; i < recordCount; i++) {
      rawIO.writeShortLittleEndian(extraBuf, 0x1000 + i);
      rawIO.writeShortLittleEndian(extraBuf, 1);
      extraBuf.write(0);
    }
    byte[] extraBytes = extraBuf.toByteArray();

    // Local file header: 30 bytes fixed + variable filename + variable extra
    // Signature
    rawIO.writeIntLittleEndian(out, (int) HeaderSignature.LOCAL_FILE_HEADER.getValue());
    // Version needed
    rawIO.writeShortLittleEndian(out, 20);
    // General purpose flag
    rawIO.writeShortLittleEndian(out, 0x0800); // UTF-8 flag set
    // Compression method (stored)
    rawIO.writeShortLittleEndian(out, 0);
    // Last mod time
    rawIO.writeIntLittleEndian(out, 0);
    // CRC-32
    rawIO.writeIntLittleEndian(out, 0);
    // Compressed size (0 - empty entry)
    rawIO.writeIntLittleEndian(out, 0);
    // Uncompressed size (0)
    rawIO.writeIntLittleEndian(out, 0);
    // File name length
    rawIO.writeShortLittleEndian(out, fileNameBytes.length);
    // Extra field length
    rawIO.writeShortLittleEndian(out, extraBytes.length);
    // File name
    out.write(fileNameBytes);
    // Extra field
    out.write(extraBytes);

    // No file data (stored, 0 bytes)
  }

  /**
   * Write a short (2 bytes) in little-endian to a RandomAccessFile.
   */
  private void writeShortLE(RandomAccessFile raf, int value) throws IOException {
    raf.write(value & 0xFF);
    raf.write((value >> 8) & 0xFF);
  }
}
