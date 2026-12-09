package net.lingala.zip4j.headers;

import net.lingala.zip4j.AbstractIT;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.io.outputstream.SplitOutputStream;
import net.lingala.zip4j.model.CentralDirectory;
import net.lingala.zip4j.model.EndOfCentralDirectoryRecord;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.LocalFileHeader;
import net.lingala.zip4j.model.ZipModel;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import net.lingala.zip4j.model.enums.RandomAccessFileMode;
import net.lingala.zip4j.util.BitUtils;
import net.lingala.zip4j.util.InternalZipConstants;
import net.lingala.zip4j.util.RawIO;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static net.lingala.zip4j.util.InternalZipConstants.MAX_FILE_NAME_LENGTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

public class HeaderReaderIT extends AbstractIT {

  private static final String FILE_NAME_PREFIX = "FILE_NAME_ÄÜß_";
  private static final String END_OF_CENTRAL_DIR_COMMENT = "END_OF_CENTRAL_DIR_COMMENT_ÜÄÖÖÖÄ";

  private FileHeaderFactory fileHeaderFactory = new FileHeaderFactory();
  private HeaderReader headerReader = new HeaderReader();
  private HeaderWriter headerWriter = new HeaderWriter();
  private RawIO rawIO = new RawIO();

  @Test
  public void testReadAllHeadersWith10Entries() throws IOException {
    int numberOfEntries = 10;
    ZipModel actualZipModel = generateZipHeadersFile(numberOfEntries, EncryptionMethod.NONE);

    try(RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      verifyZipModel(readZipModel, 10, false);
      assertThat(readZipModel.getEndOfCentralDirectoryRecord().getComment()).isEmpty();
    }
  }

  @Test
  public void testReadAllHeadersWithEndOfCentralDirectoryComment() throws IOException {
    ZipModel actualZipModel = generateZipModel(1);
    actualZipModel.getEndOfCentralDirectoryRecord().setComment(END_OF_CENTRAL_DIR_COMMENT);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try(RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      verifyZipModel(readZipModel, 1, false);

      EndOfCentralDirectoryRecord endOfCentralDirectoryRecord = readZipModel.getEndOfCentralDirectoryRecord();
      assertThat(endOfCentralDirectoryRecord.getComment()).isEqualTo(END_OF_CENTRAL_DIR_COMMENT);
    }
  }

  @Test
  public void testReadAllWithoutEndOfCentralDirectoryRecordThrowsException() throws IOException {
    try(RandomAccessFile randomAccessFile = new RandomAccessFile(temporaryFolder.newFile(),
        RandomAccessFileMode.WRITE.getValue())) {
      //Create an empty file
      randomAccessFile.seek(4000);
      randomAccessFile.write(1);

      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).isEqualTo("Zip headers not found. Probably not a zip file");
    }
  }

  @Test
  public void testReadAllWithoutEnoughHeaderDataThrowsException() throws IOException {
    try(RandomAccessFile randomAccessFile = new RandomAccessFile(temporaryFolder.newFile(),
        RandomAccessFileMode.WRITE.getValue())) {
      //Create an empty file
      randomAccessFile.seek(1000);
      randomAccessFile.write(1);

      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).isEqualTo("Zip headers not found. Probably not a zip file");
      assertThat(e.getCause() instanceof IOException);
    }
  }

  @Test
  public void testReadAllWithoutFileHeaderSignatureThrowsException() throws IOException {
    ZipModel actualZipModel = generateZipModel(2);
    actualZipModel.getCentralDirectory().getFileHeaders().get(1).setSignature(HeaderSignature.DIGITAL_SIGNATURE);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try(RandomAccessFile randomAccessFile = new RandomAccessFile(actualZipModel.getZipFile(),
        RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).isEqualTo("Expected central directory entry not found (#2)");
    }
  }

  @Test
  public void testReadAllWithoutFileNameThrowsException() throws IOException {
    ZipModel actualZipModel = generateZipModel(1);
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setFileName(null);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = new RandomAccessFile(actualZipModel.getZipFile(),
        RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(randomAccessFile, HeaderReaderIT.this.buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).isEqualTo("Invalid entry name in file header");
    }
  }

  @Test
  public void testReadAllWithJapaneseCharacters() throws IOException {
    testWithoutUtf8FileName("公ゃ的年社", "育ざどろめ", true, false);
  }

  @Test
  public void testReadAllWithoutUtf8FlagDecodesWithoutCharsetFlagForJapaneseCharactersMatches()
      throws IOException {
    testWithoutUtf8FileName("公ゃ的年社", "育ざどろめ", true, true, InternalZipConstants.CHARSET_UTF_8);
  }

  @Test
  public void testReadAllWithoutUtf8FlagAndWithoutCharsetForJapaneseCharactersDoesNotMatch()
      throws IOException {
    testWithoutUtf8FileName("公ゃ的年社", "育ざどろめ", false, true, null);
  }

  @Test
  public void testReadAllWithoutUtf8FlagDecodesWithoutCharsetFlagForEnglishCharactersMatches()
      throws IOException {
    testWithoutUtf8FileName("SOME_TEXT", "SOME_COMMENT", true, true);
  }

  @Test
  public void testReadAllWithAesEncryption() throws IOException {
    ZipModel actualZipModel = generateZipHeadersFile(3, EncryptionMethod.AES);

    try(RandomAccessFile randomAccessFile = new RandomAccessFile(actualZipModel.getZipFile(),
        RandomAccessFileMode.READ.getValue())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      for (FileHeader fileHeader : readZipModel.getCentralDirectory().getFileHeaders()) {
        assertThat(fileHeader.getAesExtraDataRecord()).isNotNull();
        assertThat(fileHeader.getAesExtraDataRecord().getAesKeyStrength()).isEqualTo(AesKeyStrength.KEY_STRENGTH_256);
      }
    }
  }

  @Test
  public void testReadAllWithStandardZipEncryption() throws IOException {
    ZipModel actualZipModel = generateZipHeadersFile(3, EncryptionMethod.ZIP_STANDARD);

    try(RandomAccessFile randomAccessFile = new RandomAccessFile(actualZipModel.getZipFile(),
        RandomAccessFileMode.READ.getValue())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      for (FileHeader fileHeader : readZipModel.getCentralDirectory().getFileHeaders()) {
        assertThat(fileHeader.isEncrypted()).isTrue();
        assertThat(fileHeader.getEncryptionMethod()).isEqualTo(EncryptionMethod.ZIP_STANDARD);
        assertThat(fileHeader.getAesExtraDataRecord()).isNull();
      }
    }
  }

  @Test
  public void testReadAllZip64Format() throws IOException {
    ZipModel actualZipModel = generateZipModel(1);
    long entrySize = InternalZipConstants.ZIP_64_SIZE_LIMIT + 1;
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setUncompressedSize(entrySize);
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setCompressedSize(entrySize + 100);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try(RandomAccessFile randomAccessFile = new RandomAccessFile(actualZipModel.getZipFile(),
        RandomAccessFileMode.READ.getValue())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      assertThat(readZipModel.isZip64Format()).isTrue();
      assertThat(readZipModel.getZip64EndOfCentralDirectoryRecord()).isNotNull();
      assertThat(readZipModel.getZip64EndOfCentralDirectoryLocator()).isNotNull();
      FileHeader fileHeader = actualZipModel.getCentralDirectory().getFileHeaders().get(0);
      assertThat(fileHeader.getUncompressedSize()).isEqualTo(entrySize);
      assertThat(fileHeader.getCompressedSize()).isEqualTo(entrySize + 100);
    }
  }

  @Test
  public void testReadLocalFileHeader() throws IOException {
    long entrySize = InternalZipConstants.ZIP_64_SIZE_LIMIT + 1;
    File headerFile = generateAndWriteLocalFileHeader(entrySize, EncryptionMethod.NONE);

    try(InputStream inputStream = new FileInputStream(headerFile)) {
      LocalFileHeader readLocalFileHeader = headerReader.readLocalFileHeader(inputStream, InternalZipConstants.CHARSET_UTF_8);
      assertThat(readLocalFileHeader).isNotNull();
      assertThat(readLocalFileHeader.getCompressedSize()).isEqualTo(entrySize);
      assertThat(readLocalFileHeader.getUncompressedSize()).isEqualTo(entrySize);
    }
  }

  @Test
  public void testReadLocalFileHeaderWithAesEncryption() throws IOException {
    long entrySize = InternalZipConstants.ZIP_64_SIZE_LIMIT - 1001 ;
    File headerFile = generateAndWriteLocalFileHeader(entrySize, EncryptionMethod.AES);

    try(InputStream inputStream = new FileInputStream(headerFile)) {
      LocalFileHeader readLocalFileHeader = headerReader.readLocalFileHeader(inputStream, InternalZipConstants.CHARSET_UTF_8);
      assertThat(readLocalFileHeader).isNotNull();
      assertThat(readLocalFileHeader.getCompressedSize()).isEqualTo(entrySize);
      assertThat(readLocalFileHeader.getUncompressedSize()).isEqualTo(entrySize);
      assertThat(readLocalFileHeader.getAesExtraDataRecord()).isNotNull();
      assertThat(readLocalFileHeader.getAesExtraDataRecord().getAesKeyStrength())
          .isEqualTo(AesKeyStrength.KEY_STRENGTH_256);
    }
  }

  @Test
  public void testReadLocalFileHeaderWithTemporarySpanningMarker() throws IOException {
    long entrySize = InternalZipConstants.ZIP_64_SIZE_LIMIT + 1;
    File headerFile = generateAndWriteLocalFileHeader(HeaderSignature.TEMPORARY_SPANNING_MARKER, entrySize, EncryptionMethod.NONE);

    try(InputStream inputStream = new FileInputStream(headerFile)) {
      LocalFileHeader readLocalFileHeader = headerReader.readLocalFileHeader(inputStream, InternalZipConstants.CHARSET_UTF_8);
      assertThat(readLocalFileHeader).isNotNull();
      assertThat(readLocalFileHeader.getCompressedSize()).isEqualTo(entrySize);
      assertThat(readLocalFileHeader.getUncompressedSize()).isEqualTo(entrySize);
    }
  }

  @Test
  public void testReadAllWithFileNameAtMaxLengthSucceeds() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH];
    Arrays.fill(chars, 'a');
    String longName = new String(chars);

    ZipModel actualZipModel = generateZipModel(1);
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setFileName(longName);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      assertThat(readZipModel.getCentralDirectory().getFileHeaders()).hasSize(1);
      assertThat(readZipModel.getCentralDirectory().getFileHeaders().get(0).getFileName()).isEqualTo(longName);
    }
  }

  @Test
  public void testReadAllWithFileNameExceedingMaxLengthThrowsException() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH + 1];
    Arrays.fill(chars, 'a');
    String oversizedName = new String(chars);

    ZipModel actualZipModel = generateZipModel(1);
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setFileName(oversizedName);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("File name length exceeds maximum allowed length");
      assertThat(e.getMessage()).contains("central directory entry #1");
    }
  }

  @Test
  public void testReadAllWithFileCommentAtMaxLengthSucceeds() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH];
    Arrays.fill(chars, 'b');
    String longComment = new String(chars);

    ZipModel actualZipModel = generateZipModel(1);
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setFileComment(longComment);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      assertThat(readZipModel.getCentralDirectory().getFileHeaders()).hasSize(1);
      assertThat(readZipModel.getCentralDirectory().getFileHeaders().get(0).getFileComment()).isEqualTo(longComment);
    }
  }

  @Test
  public void testReadAllWithFileCommentExceedingMaxLengthThrowsException() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH + 1];
    Arrays.fill(chars, 'b');
    String oversizedComment = new String(chars);

    ZipModel actualZipModel = generateZipModel(1);
    actualZipModel.getCentralDirectory().getFileHeaders().get(0).setFileComment(oversizedComment);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("File comment length exceeds maximum allowed length");
      assertThat(e.getMessage()).contains("central directory entry #1");
    }
  }

  @Test
  public void testReadAllWithOversizedFieldOnLaterEntryReportsCorrectIndex() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH + 1];
    Arrays.fill(chars, 'c');
    String oversizedName = new String(chars);

    ZipModel actualZipModel = generateZipModel(3);
    actualZipModel.getCentralDirectory().getFileHeaders().get(2).setFileName(oversizedName);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("central directory entry #3");
    }
  }

  @Test
  public void testReadLocalFileHeaderWithFileNameAtMaxLengthSucceeds() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH];
    Arrays.fill(chars, 'd');
    String longName = new String(chars);

    File headerFile = generateAndWriteLocalFileHeaderWithName(longName);

    try (InputStream inputStream = new FileInputStream(headerFile)) {
      LocalFileHeader readLocalFileHeader = headerReader.readLocalFileHeader(inputStream, InternalZipConstants.CHARSET_UTF_8);
      assertThat(readLocalFileHeader).isNotNull();
      assertThat(readLocalFileHeader.getFileName()).isEqualTo(longName);
    }
  }

  @Test
  public void testReadLocalFileHeaderWithFileNameExceedingMaxLengthThrowsException() throws IOException {
    char[] chars = new char[MAX_FILE_NAME_LENGTH + 1];
    Arrays.fill(chars, 'd');
    String oversizedName = new String(chars);

    File headerFile = generateAndWriteLocalFileHeaderWithName(oversizedName);

    try (InputStream inputStream = new FileInputStream(headerFile)) {
      headerReader.readLocalFileHeader(inputStream, InternalZipConstants.CHARSET_UTF_8);
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("File name length exceeds maximum allowed length");
      assertThat(e.getMessage()).contains("local file header");
    }
  }

  @Test
  public void testReadAllWithAggregateSizeWithinBudgetSucceeds() throws IOException {
    // 3 entries with ~100-byte names; set budget to 500 so the total (~300 bytes) fits
    final HeaderReader headerReader = new HeaderReader(500);

    ZipModel actualZipModel = generateZipModel(3);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      assertThat(readZipModel.getCentralDirectory().getFileHeaders()).hasSize(3);
    }
  }

  @Test
  public void testReadAllWithAggregateSizeExceedingBudgetThrowsException() throws IOException {
    // 3 entries with ~100-byte names; set budget low enough that the aggregate exceeds it
    final HeaderReader headerReader = new HeaderReader(30);

    ZipModel actualZipModel = generateZipModel(3);
    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try (RandomAccessFile randomAccessFile = initializeRandomAccessFile(actualZipModel.getZipFile())) {
      headerReader.readAllHeaders(randomAccessFile, buildDefaultConfig());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("Aggregate file name and comment size");
      assertThat(e.getMessage()).contains("exceeds limit of");
    }
  }

  @Test
  public void testReadDataDescriptorWithSignature() {

  }

  @Test
  public void duplicateOffsetOnSameDiskThrowsException() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    headers.get(1).setOffsetLocalHeader(headers.get(0).getOffsetLocalHeader());

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(raf, buildDefaultConfig());
      fail("Should have thrown ZipException for duplicate offset");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("multiple central directory entries point to the same local file header offset");
    }
  }

  @Test
  public void uniqueOffsetsParseSuccessfully() throws IOException {
    ZipModel zipModel = generateZipModel(5);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    for (int i = 0; i < headers.size(); i++) {
      headers.get(i).setOffsetLocalHeader(i * 1000L);
    }

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      assertThat(readModel.getCentralDirectory().getFileHeaders()).hasSize(5);
    }
  }

  @Test
  public void directoryEntriesWithDuplicateOffsetsAreAllowed() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();

    headers.get(0).setFileName("dir1/");
    headers.get(0).setOffsetLocalHeader(0);
    headers.get(1).setFileName("dir2/");
    headers.get(1).setOffsetLocalHeader(0);
    headers.get(2).setOffsetLocalHeader(100);

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      assertThat(readModel.getCentralDirectory().getFileHeaders()).hasSize(3);
    }
  }

  @Test
  public void sameOffsetOnDifferentDisksInNonSplitArchiveIsRejected() throws IOException {
    // Regression for Finding 4: a non-split archive extracts every entry from offsetLocalHeader and
    // ignores diskNumberStart, so duplicate central-directory entries at the same offset re-inflate the
    // same local header. Giving each a distinct (attacker-controlled) disk number must NOT bypass the
    // duplicate-offset guard -- otherwise it is a decompression-bomb amplification vector.
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();

    headers.get(0).setOffsetLocalHeader(0);
    headers.get(0).setDiskNumberStart(0);
    headers.get(1).setOffsetLocalHeader(0);
    headers.get(1).setDiskNumberStart(1);
    headers.get(2).setOffsetLocalHeader(0);
    headers.get(2).setDiskNumberStart(2);

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(raf, buildDefaultConfig());
      fail("Should have thrown ZipException for duplicate offset across forged disk numbers");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("multiple central directory entries point to the same local file header offset");
    }
  }

  @Test
  public void sameOffsetOnDifferentDisksInNonSplitArchiveWithFilesIsRejected() throws IOException {
    // Same Finding 4 vector, with named file entries (directories, which are exempt, would not trip it).
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();

    headers.get(0).setFileName("dir1/my-first-file.txt");
    headers.get(0).setOffsetLocalHeader(0);
    headers.get(0).setDiskNumberStart(0);
    headers.get(1).setFileName("dir1/my-second-file.txt");
    headers.get(1).setOffsetLocalHeader(0);
    headers.get(1).setDiskNumberStart(1);
    headers.get(2).setFileName("dir1/my-third-file.txt");
    headers.get(2).setOffsetLocalHeader(0);
    headers.get(2).setDiskNumberStart(2);

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(raf, buildDefaultConfig());
      fail("Should have thrown ZipException for duplicate offset across forged disk numbers");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("multiple central directory entries point to the same local file header offset");
    }
  }

  @Test
  public void sameOffsetOnDifferentDisksInSplitArchiveIsAllowed() throws IOException {
    // In a genuine split archive an entry is addressed by (disk, offset): two entries may legitimately
    // share the same offsetLocalHeader on different disks, so the duplicate-offset guard must key on
    // (disk, offset) and allow them. Complements the Finding 4 tests so the fix does not over-correct
    // to an offset-only key that would reject valid split archives.
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();

    headers.get(0).setOffsetLocalHeader(0);
    headers.get(0).setDiskNumberStart(0);
    headers.get(1).setOffsetLocalHeader(0);
    headers.get(1).setDiskNumberStart(1);
    headers.get(2).setOffsetLocalHeader(0);
    headers.get(2).setDiskNumberStart(2);

    File headersFile = writeZipHeaders(zipModel);
    // The test writer always emits a single-disk (non-split) container; flip the end-of-central-directory
    // "number of this disk" field so the archive reads back as a genuine split archive.
    forceNonZeroNumberOfThisDisk(headersFile, 2);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      assertThat(readModel.isSplitArchive()).isTrue();
      assertThat(readModel.getCentralDirectory().getFileHeaders()).hasSize(3);
    }
  }

  @Test
  public void mixedDirectoryAndFileWithSameOffsetAllowsDirectoryRejectsFile() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();

    headers.get(0).setFileName("file.txt");
    headers.get(0).setOffsetLocalHeader(0);
    headers.get(1).setFileName("dir/");
    headers.get(1).setOffsetLocalHeader(0);
    headers.get(2).setFileName("file2.txt");
    headers.get(2).setOffsetLocalHeader(0);

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(raf, buildDefaultConfig());
      fail("Should have thrown ZipException for duplicate file offset");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("multiple central directory entries point to the same local file header offset");
    }
  }

  @Test
  public void exactRepeatOfEntryIsSkipped() throws IOException {
    // Some published jars (e.g. asm-util-5.0.3-sources.jar) list the same entry twice in the central directory
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    copyEntryDetails(headers.get(1), headers.get(2));

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      List<FileHeader> readHeaders = readModel.getCentralDirectory().getFileHeaders();
      assertThat(readHeaders).hasSize(2);
      assertThat(readHeaders.get(0).getFileName()).isEqualTo(headers.get(0).getFileName());
      assertThat(readHeaders.get(1).getFileName()).isEqualTo(headers.get(1).getFileName());
    }
  }

  @Test
  public void manyExactRepeatsOfEntryAreAllSkipped() throws IOException {
    ZipModel zipModel = generateZipModel(5);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    for (int i = 2; i < headers.size(); i++) {
      copyEntryDetails(headers.get(1), headers.get(i));
    }

    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      ZipModel readModel = headerReader.readAllHeaders(raf, buildDefaultConfig());
      assertThat(readModel.getCentralDirectory().getFileHeaders()).hasSize(2);
    }
  }

  @Test
  public void sameOffsetWithDifferentNameIsRejected() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    copyEntryDetails(headers.get(1), headers.get(2));
    headers.get(2).setFileName("another-name.txt");

    assertSameOffsetRejected(zipModel);
  }

  @Test
  public void sameOffsetAndNameWithDifferentCrcIsRejected() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    copyEntryDetails(headers.get(1), headers.get(2));
    headers.get(2).setCrc(headers.get(1).getCrc() + 1);

    assertSameOffsetRejected(zipModel);
  }

  @Test
  public void sameOffsetAndNameWithDifferentSizeIsRejected() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    copyEntryDetails(headers.get(1), headers.get(2));
    headers.get(2).setUncompressedSize(headers.get(1).getUncompressedSize() + 1);

    assertSameOffsetRejected(zipModel);
  }

  @Test
  public void exactRepeatOnForgedDiskNumberInNonSplitArchiveIsRejected() throws IOException {
    ZipModel zipModel = generateZipModel(3);
    List<FileHeader> headers = zipModel.getCentralDirectory().getFileHeaders();
    copyEntryDetails(headers.get(1), headers.get(2));
    headers.get(2).setDiskNumberStart(headers.get(1).getDiskNumberStart() + 1);

    assertSameOffsetRejected(zipModel);
  }

  private void assertSameOffsetRejected(ZipModel zipModel) throws IOException {
    File headersFile = writeZipHeaders(zipModel);

    try (RandomAccessFile raf = new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue())) {
      headerReader.readAllHeaders(raf, buildDefaultConfig());
      fail("Should have thrown ZipException for entries sharing a local file header offset");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("multiple central directory entries point to the same local file header offset");
    }
  }

  private void copyEntryDetails(FileHeader from, FileHeader to) {
    to.setFileName(from.getFileName());
    to.setOffsetLocalHeader(from.getOffsetLocalHeader());
    to.setDiskNumberStart(from.getDiskNumberStart());
    to.setCrc(from.getCrc());
    to.setCompressedSize(from.getCompressedSize());
    to.setUncompressedSize(from.getUncompressedSize());
    to.setCompressionMethod(from.getCompressionMethod());
    to.setGeneralPurposeFlag(from.getGeneralPurposeFlag().clone());
  }

  private void testWithoutUtf8FileName(String fileName, String entryComment, boolean shouldFileNamesMatch,
                                       boolean unsetUtf8Flag) throws IOException {
    testWithoutUtf8FileName(fileName, entryComment, shouldFileNamesMatch, unsetUtf8Flag, null);
  }

  private void testWithoutUtf8FileName(String fileName, String entryComment, boolean shouldFileNamesMatch,
                                       boolean unsetUtf8Flag, Charset charsetToUseForReading) throws IOException {
    ZipModel actualZipModel = generateZipModel(3);
    FileHeader secondFileHeader = actualZipModel.getCentralDirectory().getFileHeaders().get(1);

    if (unsetUtf8Flag) {
      // Unset utf8 flag
      byte[] generalPurposeBytes = secondFileHeader.getGeneralPurposeFlag();
      generalPurposeBytes[1] = BitUtils.unsetBit(generalPurposeBytes[1], 3);
      secondFileHeader.setGeneralPurposeFlag(generalPurposeBytes);
    }
    secondFileHeader.setFileName(fileName);
    secondFileHeader.setFileComment(entryComment);

    File headersFile = writeZipHeaders(actualZipModel);
    actualZipModel.setZipFile(headersFile);

    try(RandomAccessFile randomAccessFile = new RandomAccessFile(actualZipModel.getZipFile(),
        RandomAccessFileMode.READ.getValue())) {
      ZipModel readZipModel = headerReader.readAllHeaders(randomAccessFile, buildConfig(charsetToUseForReading));
      FileHeader fileHeader = readZipModel.getCentralDirectory().getFileHeaders().get(1);
      if (shouldFileNamesMatch) {
        assertThat(fileHeader.getFileName()).isEqualTo(fileName);
        assertThat(fileHeader.getFileComment()).isEqualTo(entryComment);
      } else {
        assertThat(fileHeader.getFileName()).isNotEqualTo(fileName);
        assertThat(fileHeader.getFileComment()).isNotEqualTo(entryComment);
      }

      assertThat(readZipModel.getCentralDirectory().getFileHeaders().get(0).getFileCommentLength()).isEqualTo(0);
      assertThat(readZipModel.getCentralDirectory().getFileHeaders().get(0).getFileComment()).isNull();
      assertThat(readZipModel.getCentralDirectory().getFileHeaders().get(2).getFileCommentLength()).isEqualTo(0);
      assertThat(readZipModel.getCentralDirectory().getFileHeaders().get(2).getFileComment()).isNull();
    }
  }

  private RandomAccessFile initializeRandomAccessFile(File headersFile) throws IOException {
    return new RandomAccessFile(headersFile, RandomAccessFileMode.READ.getValue());
  }

  private void verifyZipModel(ZipModel readZipModel, int numberOfExpectedEntries, boolean isZip64) {
    assertThat(readZipModel).isNotNull();
    verifyEndOfCentralDirectory(readZipModel.getEndOfCentralDirectoryRecord(), numberOfExpectedEntries, isZip64);
    verifyCentralDirectory(readZipModel.getCentralDirectory(), numberOfExpectedEntries);

  }

  private void verifyEndOfCentralDirectory(EndOfCentralDirectoryRecord endOfCentralDirectoryRecord, int numberOfEntries,
                                           boolean isZip64) {
    assertThat(endOfCentralDirectoryRecord).isNotNull();
    endOfCentralDirectoryRecord.setSignature(HeaderSignature.END_OF_CENTRAL_DIRECTORY);
    assertThat(endOfCentralDirectoryRecord.getTotalNumberOfEntriesInCentralDirectory()).isEqualTo(numberOfEntries);

    if (!isZip64) {
      assertThat(endOfCentralDirectoryRecord.getNumberOfThisDisk()).isEqualTo(0);
      assertThat(endOfCentralDirectoryRecord.getNumberOfThisDiskStartOfCentralDir()).isEqualTo(0);
      assertThat(endOfCentralDirectoryRecord.getTotalNumberOfEntriesInCentralDirectoryOnThisDisk())
          .isEqualTo(numberOfEntries);
      assertThat(endOfCentralDirectoryRecord.getSizeOfCentralDirectory()).isNotZero();
    }
  }

  private void verifyCentralDirectory(CentralDirectory centralDirectory, int numberOfExpectedEntries) {
    assertThat(centralDirectory).isNotNull();
    verifyFileHeaders(centralDirectory.getFileHeaders(), numberOfExpectedEntries);
  }

  private void verifyFileHeaders(List<FileHeader> fileHeaders, int numberOfExpectedEntries) {
    assertThat(fileHeaders).isNotEmpty();
    assertThat(fileHeaders).hasSize(numberOfExpectedEntries);

    for (int i = 0; i < numberOfExpectedEntries; i++) {
      String expectedFileName = FILE_NAME_PREFIX + i;
      FileHeader fileHeader = fileHeaders.get(i);
      assertThat(fileHeader.getFileName()).isEqualTo(expectedFileName);
      int expectedFileNameLength = expectedFileName.getBytes(InternalZipConstants.CHARSET_UTF_8).length;
      assertThat(fileHeader.getFileNameLength()).isEqualTo(expectedFileNameLength);
    }
  }

  private ZipModel generateZipHeadersFile(int numberOfEntries, EncryptionMethod encryptionMethod)
      throws IOException {
    ZipModel zipModel = generateZipModel(numberOfEntries, encryptionMethod);
    File headersFile = writeZipHeaders(zipModel);
    zipModel.setZipFile(headersFile);
    return zipModel;
  }

  private ZipModel generateZipModel(int numberOfEntries) throws ZipException {
    return generateZipModel(numberOfEntries, EncryptionMethod.NONE);
  }

  private ZipModel generateZipModel(int numberOfEntries, EncryptionMethod encryptionMethod)
      throws ZipException {
    ZipParameters zipParameters = generateZipParameters(encryptionMethod);
    ZipModel zipModel = new ZipModel();
    zipModel.getCentralDirectory().setFileHeaders(generateFileHeaders(zipParameters, numberOfEntries));
    return zipModel;
  }

  private ZipParameters generateZipParameters(EncryptionMethod encryptionMethod) {
    ZipParameters zipParameters = new ZipParameters();

    if (encryptionMethod != null && encryptionMethod != EncryptionMethod.NONE) {
      zipParameters.setEncryptFiles(true);
      zipParameters.setEncryptionMethod(encryptionMethod);
    }

    return zipParameters;
  }

  private List<FileHeader> generateFileHeaders(ZipParameters zipParameters, int numberOfEntries)
      throws ZipException {
    List<FileHeader> fileHeaders = new ArrayList<>();
    for (int i = 0; i < numberOfEntries; i++) {
      zipParameters.setFileNameInZip(FILE_NAME_PREFIX + i);
      FileHeader fileHeader = fileHeaderFactory.generateFileHeader(zipParameters, false, 0, InternalZipConstants.CHARSET_UTF_8, rawIO);
      fileHeader.setOffsetLocalHeader(i * 1000L);
      fileHeaders.add(fileHeader);
    }
    return fileHeaders;
  }

  private LocalFileHeader generateLocalFileHeader(long entrySize, EncryptionMethod encryptionMethod)
      throws ZipException {
    List<FileHeader> fileHeaders = generateFileHeaders(generateZipParameters(encryptionMethod), 1);
    LocalFileHeader localFileHeader = fileHeaderFactory.generateLocalFileHeader(fileHeaders.get(0));
    localFileHeader.setCompressedSize(entrySize);
    localFileHeader.setUncompressedSize(entrySize);
    return localFileHeader;
  }

  private File generateAndWriteLocalFileHeader(long entrySize, EncryptionMethod encryptionMethod)
          throws IOException {
    return generateAndWriteLocalFileHeader(null, entrySize, encryptionMethod);
  }

  private File generateAndWriteLocalFileHeader(HeaderSignature headerSignature, long entrySize, EncryptionMethod encryptionMethod)
          throws IOException {
    LocalFileHeader localFileHeader = generateLocalFileHeader(entrySize, encryptionMethod);

    if (encryptionMethod != null && encryptionMethod != EncryptionMethod.NONE) {
      localFileHeader.setEncrypted(true);
      localFileHeader.setEncryptionMethod(encryptionMethod);
    }

    ZipModel zipModel = generateZipModel(1);
    File headerFile = temporaryFolder.newFile();

    try(OutputStream outputStream = new FileOutputStream(headerFile)) {
      if (headerSignature != null) {
        final RawIO rawIO = new RawIO();
        rawIO.writeIntLittleEndian(outputStream, (int) headerSignature.getValue());
      }
      headerWriter.writeLocalFileHeader(zipModel, localFileHeader, outputStream, InternalZipConstants.CHARSET_UTF_8);
    }

    return headerFile;
  }

  private File generateAndWriteLocalFileHeaderWithName(String fileName) throws IOException {
    LocalFileHeader localFileHeader = generateLocalFileHeader(100, EncryptionMethod.NONE);
    localFileHeader.setFileName(fileName);

    ZipModel zipModel = generateZipModel(1);
    File headerFile = temporaryFolder.newFile();

    try (OutputStream outputStream = new FileOutputStream(headerFile)) {
      headerWriter.writeLocalFileHeader(zipModel, localFileHeader, outputStream, InternalZipConstants.CHARSET_UTF_8);
    }

    return headerFile;
  }

  private File writeZipHeaders(ZipModel zipModel) throws IOException {
    File headersFile = temporaryFolder.newFile();
    try(SplitOutputStream splitOutputStream = new SplitOutputStream(headersFile)) {
      headerWriter.finalizeZipFile(zipModel, splitOutputStream, InternalZipConstants.CHARSET_UTF_8);
      return headersFile;
    }
  }

  // Rewrites the end-of-central-directory record's "number of this disk" (and "disk where the central
  // directory starts") fields so a container produced by the single-disk test writer reads back as a
  // split archive (getNumberOfThisDisk() > 0). Locates the EOCD by scanning for its signature from the
  // end of the file; only those two 2-byte fields are changed, so the central directory offset/count
  // remain valid.
  private void forceNonZeroNumberOfThisDisk(File file, int diskNumber) throws IOException {
    byte[] bytes;
    try (RandomAccessFile raf = new RandomAccessFile(file, RandomAccessFileMode.READ.getValue())) {
      bytes = new byte[(int) raf.length()];
      raf.readFully(bytes);
    }

    long signature = HeaderSignature.END_OF_CENTRAL_DIRECTORY.getValue();
    int eocdOffset = -1;
    for (int i = bytes.length - 4; i >= 0; i--) {
      long value = (bytes[i] & 0xFFL)
          | ((bytes[i + 1] & 0xFFL) << 8)
          | ((bytes[i + 2] & 0xFFL) << 16)
          | ((bytes[i + 3] & 0xFFL) << 24);
      if (value == signature) {
        eocdOffset = i;
        break;
      }
    }
    assertThat(eocdOffset).isGreaterThanOrEqualTo(0);

    // numberOfThisDisk is the first 2-byte field after the 4-byte signature; the next 2 bytes are
    // numberOfThisDiskStartOfCentralDir. Set both so the archive is recognised as split.
    writeShortLittleEndian(bytes, eocdOffset + 4, diskNumber);
    writeShortLittleEndian(bytes, eocdOffset + 6, diskNumber);

    try (RandomAccessFile raf = new RandomAccessFile(file, RandomAccessFileMode.WRITE.getValue())) {
      raf.write(bytes);
    }
  }

  private void writeShortLittleEndian(byte[] bytes, int offset, int value) {
    bytes[offset] = (byte) (value & 0xFF);
    bytes[offset + 1] = (byte) ((value >> 8) & 0xFF);
  }
}
