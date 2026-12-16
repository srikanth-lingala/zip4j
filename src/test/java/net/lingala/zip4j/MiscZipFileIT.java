package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.io.inputstream.ZipInputStream;
import net.lingala.zip4j.model.ExtraDataRecord;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.LocalFileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.progress.ProgressMonitor;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import net.lingala.zip4j.testutils.TestUtils;
import net.lingala.zip4j.testutils.ZipFileVerifier;
import net.lingala.zip4j.util.FileUtils;
import net.lingala.zip4j.util.InternalZipConstants;
import org.junit.Test;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static java.util.Collections.singletonList;
import static net.lingala.zip4j.testutils.TestUtils.getFileNamesOfFiles;
import static net.lingala.zip4j.testutils.TestUtils.getTestFileFromResources;
import static net.lingala.zip4j.util.InternalZipConstants.MAX_ENTRY_PATH_DEPTH;
import static net.lingala.zip4j.util.Zip4jUtil.epochToExtendedDosTime;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

public class MiscZipFileIT extends AbstractIT {

  private static final String CP437_FILE_NAME = "Gr\u00fc\u00dfe.txt";

  @Test
  public void testMergeSplitZipFilesMergesSuccessfully() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, new ZipParameters(), true, InternalZipConstants.MIN_SPLIT_LENGTH);

      File mergedZipFile = new File(temporaryFolder.getRoot().getPath() + InternalZipConstants.FILE_SEPARATOR
          + "merged_zip_file.zip");
      zipFile.mergeSplitFiles(mergedZipFile);

      ZipFileVerifier.verifyZipFileByExtractingAllFiles(mergedZipFile, outputFolder, 4);
    }
  }

  @Test
  public void testMergeSplitZipFilesWithAesEncryptionMergesSuccessfully() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.AES, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, zipParameters, true, InternalZipConstants.MIN_SPLIT_LENGTH);

      File mergedZipFile = new File(temporaryFolder.getRoot().getPath() + InternalZipConstants.FILE_SEPARATOR
          + "merged_zip_file.zip");
      zipFile.mergeSplitFiles(mergedZipFile);

      ZipFileVerifier.verifyZipFileByExtractingAllFiles(mergedZipFile, PASSWORD, outputFolder, 4);
    }
  }

  @Test
  public void testGetFileHeadersReturnsEmptyListForNewZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getFileHeaders()).isEmpty();
    }
  }

  @Test
  public void testGetFileHeadersReturnsAllHeaders() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      List<FileHeader> fileHeaders = zipFile.getFileHeaders();

      assertThat(fileHeaders).isNotNull();
      assertThat(fileHeaders).hasSize(FILES_TO_ADD.size());
      verifyFileHeadersContainsFiles(fileHeaders, getFileNamesOfFiles(FILES_TO_ADD));
    }
  }

  @Test
  public void testGetFileHeadersReturnsAllHeadersAfterAddingAnotherFile() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.addFile(TestUtils.getTestFileFromResources("бореиская.txt"));

      List<FileHeader> fileHeaders = zipFile.getFileHeaders();

      assertThat(fileHeaders).isNotNull();
      assertThat(fileHeaders).hasSize(FILES_TO_ADD.size() + 1);
      List<String> fileNames = getFileNamesOfFiles(FILES_TO_ADD);
      fileNames.add("бореиская.txt");
      verifyFileHeadersContainsFiles(fileHeaders, fileNames);
    }
  }

  @Test
  public void testGetFileHeaderReturnsNullForNewZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getFileHeader("SOME_NAME")).isNull();
    }
  }

  @Test
  public void testGetFileHeaderReturnsNullWhenFileDoesNotExist() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      assertThat(zipFile.getFileHeader("SOME_NAME")).isNull();
    }
  }

  @Test
  public void testGetFileHeaderReturnsFileHeaderSuccessfully() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      FileHeader fileHeader = zipFile.getFileHeader("sample_text_large.txt");

      assertThat(fileHeader).isNotNull();
      assertThat(fileHeader.getFileName()).isEqualTo("sample_text_large.txt");
    }
  }

  @Test
  public void testGetFileHeaderReturnsFileHeaderSuccessfullyAfterAddingNewFile() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      String fileToAdd = "file_PDF_1MB.pdf";
      zipFile.addFile(TestUtils.getTestFileFromResources(fileToAdd));

      FileHeader fileHeader = zipFile.getFileHeader(fileToAdd);

      assertThat(fileHeader).isNotNull();
      assertThat(fileHeader.getFileName()).isEqualTo(fileToAdd);
    }
  }

  @Test
  public void testIsEncryptedReturnsFalseForNewZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.isEncrypted()).isFalse();
    }
  }

  @Test
  public void testIsEncryptedReturnsFalseForNonEncryptedZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      assertThat(zipFile.isEncrypted()).isFalse();
    }
  }

  @Test
  public void testIsEncryptedReturnsTrueForStandardZipEncryption() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.ZIP_STANDARD, null);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFiles(FILES_TO_ADD, zipParameters);

      assertThat(zipFile.isEncrypted()).isTrue();
    }
  }

  @Test
  public void testIsEncryptedReturnsTrueForAesEncryption() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.AES, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFiles(FILES_TO_ADD, zipParameters);

      assertThat(zipFile.isEncrypted()).isTrue();
    }
  }

  @Test
  public void testIsEncryptedReturnsTrueAfterAddingAnEncryptedFile() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.AES, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text_large.txt"), zipParameters);

      assertThat(zipFile.isEncrypted()).isTrue();
    }
  }

  @Test
  public void testIsEncryptedReturnsFalseAfterRemovingAllEncryptedFiles() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.AES, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text_large.txt"), zipParameters);
      zipFile.removeFile("sample_text_large.txt");

      assertThat(zipFile.isEncrypted()).isFalse();
    }
  }

  @Test
  public void testIsSplitArchiveReturnsFalseForNewlyCreatedZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.isSplitArchive()).isFalse();
    }
  }

  @Test
  public void testIsSplitArchiveReturnsFalseForNonSplitZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      assertThat(zipFile.isSplitArchive()).isFalse();
    }
  }

  @Test
  public void testIsSplitArchiveReturnsTrueForSplitZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, new ZipParameters(), true, InternalZipConstants.MIN_SPLIT_LENGTH);

      assertThat(zipFile.isSplitArchive()).isTrue();
    }
  }

  @Test
  public void testIsSplitArchiveReturnsFalseWhenCreatedAsSplitZipButNotSplit() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.createSplitZipFile(FILES_TO_ADD, new ZipParameters(), true, InternalZipConstants.MIN_SPLIT_LENGTH);
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.isSplitArchive()).isFalse();
    }
  }

  @Test
  public void testIsSplitArchiveReturnsFalseForMergedZipFile() throws IOException {
    File mergedZipFile = new File(temporaryFolder.getRoot().getPath() + InternalZipConstants.FILE_SEPARATOR
        + "merged.zip");
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, new ZipParameters(), true, InternalZipConstants.MIN_SPLIT_LENGTH);

      zipFile.mergeSplitFiles(mergedZipFile);
    }

    try (ZipFile zipFile = new ZipFile(mergedZipFile)) {
      assertThat(zipFile.isSplitArchive()).isFalse();
    }
  }

  @Test
  public void testSetComment() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.setComment("SOME_COMMENT");
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getComment()).isEqualTo("SOME_COMMENT");
    }
  }

  @Test
  public void testSetCommentWithChineseCharacters() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.setCharset(Charset.forName("GBK"));
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.setComment("测试中文");
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.setCharset(Charset.forName("GBK"));
      assertThat(zipFile.getComment()).isEqualTo("测试中文");
    }
  }

  @Test
  public void testSetCommentWithGermanCharacters() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.setComment("ÄÜÖÖÜSDSDS");
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getComment()).isEqualTo("ÄÜÖÖÜSDSDS");
    }
  }

  @Test
  public void testSetCommentForMergedZipRetainsComment() throws IOException {
    String comment = "SOME_COMMENT";
    File mergedZipFile = new File(temporaryFolder.getRoot().getPath() + InternalZipConstants.FILE_SEPARATOR
        + "merged.zip");
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, new ZipParameters(), true, InternalZipConstants.MIN_SPLIT_LENGTH);

      zipFile.setComment(comment);
      assertThat(zipFile.getComment()).isEqualTo(comment);

      zipFile.mergeSplitFiles(mergedZipFile);
    }

    try (ZipFile zipFile = new ZipFile(mergedZipFile)) {
      assertThat(zipFile.getComment()).isEqualTo(comment);
    }
  }

  @Test
  public void testSetCommentWithEmptyStringRemovesComment() throws IOException {
    String comment = "SOME_COMMENT";
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      zipFile.setComment(comment);
      assertThat(zipFile.getComment()).isEqualTo(comment);

      zipFile.setComment("");
      assertThat(zipFile.getComment()).isEqualTo("");
    }

    //Make sure comment is empty and not null also when a new instance is now created
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getComment()).isEqualTo("");
    }
  }

  @Test
  public void testGetInputStreamWithoutEncryptionReturnsSuccessfully() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      try (InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader("sample_text_large.txt"))) {
        assertThat(inputStream).isNotNull();
        verifyInputStream(inputStream, TestUtils.getTestFileFromResources("sample_text_large.txt"));
      }
    }
  }

  @Test
  public void testGetInputStreamWithAesEncryptionReturnsSuccessfully() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.AES, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFiles(FILES_TO_ADD, zipParameters);

      try (InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader("sample_text_large.txt"))) {
        assertThat(inputStream).isNotNull();
        verifyInputStream(inputStream, TestUtils.getTestFileFromResources("sample_text_large.txt"));
      }
    }
  }

  @Test
  public void testGetInputStreamWithAesEncryptionAndSplitFileReturnsSuccessfully() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.AES, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, zipParameters, true, InternalZipConstants.MIN_SPLIT_LENGTH);

      try (InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader("file_PDF_1MB.pdf"))) {
        assertThat(inputStream).isNotNull();
        verifyInputStream(inputStream, TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      }
    }

    //Check also with a new instance
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      try (InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader("file_PDF_1MB.pdf"))) {
        verifyInputStream(inputStream, TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      }
    }
  }

  @Test
  public void testIsValidZipFileReturnsFalseForNonZipFile() throws IOException {
    try (ZipFile zipFile = new ZipFile(TestUtils.getTestFileFromResources("sample_text_large.txt"))) {
      assertThat(zipFile.isValidZipFile()).isFalse();
    }
  }

  @Test
  public void testIsValidZipFileReturnsFalseForNonExistingZip() throws IOException {
    try (ZipFile zipFile = new ZipFile("DoesNoExist")) {
      assertThat(zipFile.isValidZipFile()).isFalse();
    }
  }

  @Test
  public void testIsValidZipFileReturnsTrueForAValidZip() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      assertThat(zipFile.isValidZipFile()).isTrue();
    }
  }

  @Test
  public void testGetSplitZipFilesReturnsJustZipFileForNonSplit() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);

      List<File> splitZipFiles = zipFile.getSplitZipFiles();

      assertThat(splitZipFiles).hasSize(1);
      assertThat(splitZipFiles.get(0)).hasName(generatedZipFile.getName());
    }
  }

  @Test
  public void testGetSplitZipFilesReturnsAllSplitZipFiles() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      List<File> filesToAdd = new ArrayList<>(FILES_TO_ADD);
      filesToAdd.add(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));
      zipFile.createSplitZipFile(filesToAdd, new ZipParameters(), true, InternalZipConstants.MIN_SPLIT_LENGTH);

      List<File> splitZipFiles = zipFile.getSplitZipFiles();

      assertThat(splitZipFiles).hasSize(15);
      verifySplitZipFileNames(splitZipFiles, FileUtils.getZipFileNameWithoutExtension(generatedZipFile.getName()));
    }
  }

  @Test
  public void testRenameZipFileAfterExtractionWithInputStreamSucceeds() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFiles(FILES_TO_ADD);
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      FileHeader fileHeader = zipFile.getFileHeader("sample_text1.txt");

      assertThat(fileHeader).isNotNull();

      try(InputStream inputStream = zipFile.getInputStream(fileHeader)) {
        assertThat(inputStream.read(new byte[100])).isPositive();
      }

      File newFile = temporaryFolder.newFile("NEW_FILE_NAME.ZIP");
      String oldFile = generatedZipFile.getPath();

      if(FileUtils.isWindows())
      {
        assertThat(newFile.delete()).isTrue();
      }

      assertThat(generatedZipFile.renameTo(newFile)).isTrue();
      assertThat(new File(oldFile)).doesNotExist();
    }
  }

  @Test
  public void testZipSlipFix() throws Exception {
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip("../../bad.txt");

    try (ZipFile zip = new ZipFile(generatedZipFile)) {
      zip.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      try {
        zip.extractAll(outputFolder.getAbsolutePath());
        fail("zip4j is vulnerable for slip zip");
      } catch (ZipException e) {
        assertThat(e).hasMessageStartingWith("illegal file name that breaks out of the target directory: ");
      }
    }
  }

  @Test
  public void testZipSlipFixWithFileNameStartingWithParentDirectoryThrowsException() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      ZipParameters zipParameters = new ZipParameters();
      zipParameters.setFileNameInZip("../somename.pdf");
      zipFile.addFile(FILES_TO_ADD.get(0), zipParameters);

      // Important here is that the name of the file in zip ("somename.pdf") should start with the
      // name of the directory being extracted to ("some"). "somename.pdf" starts with "some".
      assertThatThrownBy(() -> zipFile.extractAll(outputFolder.getPath() + File.separator + "some"))
          .isInstanceOf(ZipException.class)
          .hasMessageContaining("illegal file name that breaks out of the target directory");
    }
  }

  @Test
  public void testUnzipFileZipSlipWithNotNormalizedTarget() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFiles(FILES_TO_ADD);
      zipFile.extractAll(new File(outputFolder.getPath(),
              ".." + InternalZipConstants.FILE_SEPARATOR + outputFolder.getName()).getAbsolutePath());
    }
  }

  @Test
  public void testExtractFileDeletesOutputFileWhenWrongPassword() throws IOException {
    ZipParameters zipParameters = createZipParameters(EncryptionMethod.ZIP_STANDARD, AesKeyStrength.KEY_STRENGTH_256);
    try (ZipFile zipFile = new ZipFile(generatedZipFile, PASSWORD)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile, "WRONG_PASSWORD".toCharArray())) {
      zipFile.extractAll(outputFolder.getCanonicalPath());
      fail("Should throw an exception");
    } catch (ZipException e) {
      assertThat(new File(outputFolder.getCanonicalPath() + "sample_text1.txt")).doesNotExist();
      assertThat(e.getType()).isEqualTo(ZipException.Type.WRONG_PASSWORD);
    }
  }

  @Test
  public void testCustomThreadFactory() throws IOException, InterruptedException {
    final List<Thread> createdThreads = new ArrayList<>();
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.setThreadFactory(r -> {
        Thread t = new Thread(r, "CustomThreadFactoryTest");
        createdThreads.add(t);
        return t;
      });
      zipFile.setRunInThread(true);

      zipFile.addFile(getTestFileFromResources("sample_text1.txt"));

      assertThat(createdThreads).hasSize(1);
      createdThreads.get(0).join(10_000);
      assertThat(createdThreads.get(0).isAlive()).isFalse();
      assertThat(zipFile.getProgressMonitor().getResult()).isEqualTo(ProgressMonitor.Result.SUCCESS);
    }
  }

  @Test
  public void testGetExecutorServiceIsNullWhenNotInThreadMode() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"));
      assertThat(zipFile.getExecutorService()).isNull();
    }
  }

  @Test
  public void testGetExecutorServiceIsNotNullWhenInThreadMode() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.setRunInThread(true);
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"));
      assertThat(zipFile.getExecutorService()).isNotNull();
    }
  }

  @Test
  public void testFileHeaderLastModifiedTimeEpoch() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      File fileToAdd = TestUtils.getTestFileFromResources("file_PDF_1MB.pdf");
      zipFile.addFile(fileToAdd);
      FileHeader fileHeader = zipFile.getFileHeader("file_PDF_1MB.pdf");
      assertThat(fileHeader.getLastModifiedTimeEpoch()).isEqualTo(fileToAdd.lastModified());
    }
  }

  @Test
  public void testVerifyZipFileForNonSplitZipFileReturnsTrue() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"));

      assertThat(zipFile.isValidZipFile()).isTrue();
    }
  }

  @Test
  public void testVerifyZipFileForNonZipFileReturnsFalse() throws IOException {
    try (ZipFile zipFile = new ZipFile(TestUtils.getTestFileFromResources("sample.pdf"))) {
      assertThat(zipFile.isValidZipFile()).isFalse();
    }
  }

  @Test
  public void testVerifyZipFileForSplitZipFileReturnsTrueWhenAllSplitFilesExists() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.createSplitZipFile(singletonList(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf")), new ZipParameters(),
              true, InternalZipConstants.MIN_SPLIT_LENGTH);

      assertThat(zipFile.isValidZipFile()).isTrue();
    }
  }

  @Test
  public void testVerifyZipFileForSplitZipFileReturnsFalseWhenOneSplitFileDoesNotExist() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.createSplitZipFile(singletonList(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf")), new ZipParameters(),
              true, InternalZipConstants.MIN_SPLIT_LENGTH);
      String firstSplitFileName = zipFile.getFile().getName().replace(".zip", ".z02");
      File firstSplitFile = Paths.get(zipFile.getFile().getParentFile().getPath(), firstSplitFileName).toFile();
      if (!firstSplitFile.delete()) {
        throw new RuntimeException("Unable to delete a split file of zip which is a requirement to run this test");
      }

      assertThat(zipFile.isValidZipFile()).isFalse();
    }
  }

  @Test
  public void testCloseSuccessfullyClosesAllInputStreams() throws IOException {
    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFile(TestUtils.getTestFileFromResources("after_deflate_remaining_bytes.bin"));
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setCompressionMethod(CompressionMethod.STORE);
    zipParameters.setEncryptionMethod(EncryptionMethod.AES);
    zipFile.addFile(TestUtils.getTestFileFromResources("file_PDF_1MB.pdf"), zipParameters);
    zipParameters.setEncryptionMethod(EncryptionMethod.ZIP_STANDARD);
    zipFile.addFile(TestUtils.getTestFileFromResources("sample.pdf"), zipParameters);
    zipParameters.setCompressionMethod(CompressionMethod.DEFLATE);
    zipParameters.setEncryptionMethod(EncryptionMethod.AES);
    zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

    List<InputStream> inputStreams = new ArrayList<>();
    for (FileHeader fileHeader : zipFile.getFileHeaders()) {
      inputStreams.add(zipFile.getInputStream(fileHeader));
    }
    zipFile.close();

    assertThat(inputStreams).hasSize(4);
    assertInputStreamsAreClosed(inputStreams);
  }

  @Test
  public void testCloseZipFileByTryWithResourceSuccessfullyClosesAllOpenStreams() throws IOException {
    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFiles(FILES_TO_ADD);
    List<InputStream> inputStreams = new ArrayList<>();

    try(ZipFile closeableZipFile = new ZipFile(generatedZipFile)) {
      for (FileHeader fileHeader : closeableZipFile.getFileHeaders()) {
        inputStreams.add(closeableZipFile.getInputStream(fileHeader));
      }
    }

    assertThat(inputStreams).hasSize(3);
    assertInputStreamsAreClosed(inputStreams);
  }

  @Test
  public void testCloseZipFileMultipleTimesClosesAllStreams() throws IOException {
    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFiles(FILES_TO_ADD);
    List<InputStream> inputStreams = new ArrayList<>();

    // First open the inputstreams
    for (FileHeader fileHeader : zipFile.getFileHeaders()) {
      inputStreams.add(zipFile.getInputStream(fileHeader));
    }
    // Close it for the first time
    zipFile.close();
    assertInputStreamsAreClosed(inputStreams);

    //Now open an inputstream again
    InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader(FILES_TO_ADD.get(0).getName()));

    // Closing it now again should close the inputstream as well
    zipFile.close();

    assertInputStreamsAreClosed(Collections.singletonList(inputStream));
  }

  @Test
  public void testAddAndExtractFilesToZipWithUtf8PasswordEncoding() throws IOException {
    testAddAndExtractWithPasswordUtf8Encoding(true);
  }

  @Test
  public void testAddAndExtractFilesToZipWithoutUtf8PasswordEncoding() throws IOException {
    testAddAndExtractWithPasswordUtf8Encoding(false);
  }

  @Test
  public void testAddFileWithCustomLastModifiedFileTimeSetsInputTime() throws IOException, ParseException {
    ZipFile zipFile = new ZipFile(generatedZipFile);
    String string_date = "20-January-2020";
    long expectedLastModifiedTimeInMillis = new SimpleDateFormat("dd-MMM-yyyy").parse(string_date).getTime();
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setLastModifiedFileTime(expectedLastModifiedTimeInMillis);
    String fileToTestWith = "sample.pdf";

    zipFile.addFile(getTestFileFromResources(fileToTestWith), zipParameters);

    verifyLastModifiedFileTime(zipFile, fileToTestWith, expectedLastModifiedTimeInMillis);
    // Test again by instantiating zip file again to make sure that the last modified file time is correctly stored and
    // read via HeaderReader as well
    zipFile = new ZipFile(generatedZipFile);
    verifyLastModifiedFileTime(zipFile, fileToTestWith, expectedLastModifiedTimeInMillis);
  }

  @Test
  public void testExtractFileWithExtraDataRecordAndCorruptMac() throws IOException {
    File zipArchive = getTestArchiveFromResources("aes_with_extra_data_record_and_corrupt_mac.zip");
    try (ZipFile zipFile = new ZipFile(zipArchive, PASSWORD)) {
      assertThatThrownBy(() -> zipFile.extractAll(outputFolder.getPath()))
          .isInstanceOf(ZipException.class)
          .hasMessageContaining("java.io.IOException: Reached end of data for this entry, but aes verification failed");
    }
  }

  // This test was added as part of github issue #581 where a file header was modified before completely writing
  // a zip file. Any edited file header should not be written to a zip file as this can potentially corrupt the
  // zip file headers
  @Test
  public void testUpdatingFileHeaderBeforeFinalizingDoesNotWriteEditedInformationToZip() throws IOException {
    ZipFile zipFile = new ZipFile(generatedZipFile);
    final ZipParameters params = new ZipParameters();
    addStreamToZipAndUpdateFileHeader("Hello.txt", zipFile, params);
    addStreamToZipAndUpdateFileHeader("World.txt", zipFile, params);
    zipFile.close();

    zipFile = new ZipFile(generatedZipFile);
    List<FileHeader> fileHeaders = zipFile.getFileHeaders();
    for (FileHeader fileHeader : fileHeaders) {
      assertThat(fileHeader.getExtraDataRecords()).isNull();
    }
  }

  private void addStreamToZipAndUpdateFileHeader(
      final String entryName,
      final ZipFile zipFile,
      final ZipParameters params
  ) throws ZipException {
    params.setFileNameInZip(entryName);
    zipFile.addStream(new ByteArrayInputStream(new byte[256]), params);
    FileHeader fileHeader = zipFile.getFileHeader(entryName);
    List<ExtraDataRecord> extraDataRecords = new ArrayList<>();
    ExtraDataRecord dr = new ExtraDataRecord();
    dr.setHeader(0x4341);
    dr.setData(new byte[20]);
    dr.setSizeOfData(20);
    extraDataRecords.add(dr);
    fileHeader.setExtraDataRecords(extraDataRecords);
  }

  private void testAddAndExtractWithPasswordUtf8Encoding(boolean useUtf8ForPassword) throws IOException {
    char[] password = "hun 焰".toCharArray();
    try (ZipFile zipFile = new ZipFile(generatedZipFile, password)) {
      zipFile.setUseUtf8CharsetForPasswords(useUtf8ForPassword);
      ZipParameters zipParameters = new ZipParameters();
      zipParameters.setEncryptFiles(true);
      zipParameters.setEncryptionMethod(EncryptionMethod.AES);

      zipFile.addFiles(FILES_TO_ADD, zipParameters);
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile, password)) {
      zipFile.setUseUtf8CharsetForPasswords(useUtf8ForPassword);
      zipFile.extractAll(outputFolder.getPath());
      assertThat(zipFile.getFileHeaders()).hasSize(3);
    }
  }

  private void assertInputStreamsAreClosed(List<InputStream> inputStreams) {
    for (InputStream inputStream : inputStreams) {
      try {
        //noinspection ResultOfMethodCallIgnored
        inputStream.read();
        fail("Should have thrown an exception");
      } catch (IOException e) {
        assertThat(e.getMessage()).isEqualTo("Stream closed");
      }
    }
  }

  private void verifyInputStream(InputStream inputStream, File fileToCompareAgainst) throws IOException {
    File outputFile = temporaryFolder.newFile();
    try (OutputStream outputStream = Files.newOutputStream(outputFile.toPath())) {
      byte[] b = new byte[InternalZipConstants.BUFF_SIZE];
      int readLen;

      while ((readLen = inputStream.read(b)) != -1) {
        outputStream.write(b, 0, readLen);
      }
    }

    ZipFileVerifier.verifyFileContent(fileToCompareAgainst, outputFile);
  }

  private void verifySplitZipFileNames(List<File> files, String fileNameWithoutExtension) {
    for (int i = 0; i < files.size(); i++) {
      File file = files.get(i);
      String fileExtensionPrefix = ".z0";

      if (i >= 9) {
        fileExtensionPrefix = ".z";
      }

      String expectedFileName = fileNameWithoutExtension + fileExtensionPrefix + (i + 1);
      if (i == files.size() - 1) {
        expectedFileName = fileNameWithoutExtension + ".zip";
      }

      assertThat(file).hasName(expectedFileName);
    }
  }

  @Test
  public void testExtractAllWithPathDepthExceedingMaxThrowsException() throws IOException {
    StringBuilder deepName = new StringBuilder();
    for (int i = 0; i <= MAX_ENTRY_PATH_DEPTH; i++) {
      deepName.append("a/");
    }
    deepName.append("file.txt");

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip(deepName.toString());

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      try {
        zipFile.extractAll(outputFolder.getAbsolutePath());
        fail("Should have thrown ZipException for excessively deep entry path");
      } catch (ZipException e) {
        assertThat(e).hasMessageContaining("exceeds maximum allowed depth");
        assertThat(e).hasMessageContaining(String.valueOf(MAX_ENTRY_PATH_DEPTH));
      }
    }
  }

  @Test
  public void testExtractAllWithPathDepthAtMaxSucceeds() throws IOException {
    StringBuilder deepName = new StringBuilder();
    for (int i = 0; i < MAX_ENTRY_PATH_DEPTH; i++) {
      deepName.append("a/");
    }
    deepName.append("file.txt");

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip(deepName.toString());

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      // Depth exactly at the limit should not throw
      zipFile.extractAll(outputFolder.getAbsolutePath());
    }
  }

  @Test
  public void testExtractAllWithPathDepthOneOverMaxThrowsException() throws IOException {
    // Boundary: exactly MAX_ENTRY_PATH_DEPTH + 1 separators
    StringBuilder deepName = new StringBuilder();
    for (int i = 0; i <= MAX_ENTRY_PATH_DEPTH; i++) {
      deepName.append("d/");
    }

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip(deepName.toString());

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      try {
        zipFile.extractAll(outputFolder.getAbsolutePath());
        fail("Should have thrown ZipException for directory entry one over max depth");
      } catch (ZipException e) {
        assertThat(e).hasMessageContaining("exceeds maximum allowed depth");
      }
    }
  }

  @Test
  public void testExtractAllWithBackslashSeparatorsExceedingMaxThrowsException() throws IOException {
    // The depth check counts both '/' and '\\' as separators
    StringBuilder deepName = new StringBuilder();
    for (int i = 0; i <= MAX_ENTRY_PATH_DEPTH; i++) {
      deepName.append("a\\");
    }
    deepName.append("file.txt");

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip(deepName.toString());

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      try {
        zipFile.extractAll(outputFolder.getAbsolutePath());
        fail("Should have thrown ZipException for backslash-separated deep entry path");
      } catch (ZipException e) {
        assertThat(e).hasMessageContaining("exceeds maximum allowed depth");
      }
    }
  }

  @Test
  public void testExtractFileWithPathDepthExceedingMaxThrowsException() throws IOException {
    StringBuilder deepName = new StringBuilder();
    for (int i = 0; i <= MAX_ENTRY_PATH_DEPTH; i++) {
      deepName.append("a/");
    }
    deepName.append("file.txt");

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip(deepName.toString());

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      try {
        zipFile.extractFile(deepName.toString(), outputFolder.getAbsolutePath());
        fail("Should have thrown ZipException for excessively deep entry path via extractFile");
      } catch (ZipException e) {
        assertThat(e).hasMessageContaining("exceeds maximum allowed depth");
      }
    }
  }

  @Test
  public void testExtractAllWithShallowPathSucceeds() throws IOException {
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setFileNameInZip("level1/level2/level3/file.txt");

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.addFile(TestUtils.getTestFileFromResources("sample_text1.txt"), zipParameters);

      zipFile.extractAll(outputFolder.getAbsolutePath());

      File extractedFile = new File(outputFolder, "level1/level2/level3/file.txt");
      assertThat(extractedFile).exists();
    }
  }

  @Test
  public void testSetCommentKeepsNamesOfEntriesWithoutUtf8Flag() throws IOException {
    createZipWithCp437EncodedNames();

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.setComment("SOME_COMMENT");
    }

    verifyCp437EncodedNames(Arrays.asList(CP437_FILE_NAME, "other.txt"));
  }

  @Test
  public void testRemoveFileKeepsNamesOfEntriesWithoutUtf8Flag() throws IOException {
    createZipWithCp437EncodedNames();

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.removeFile("other.txt");
    }

    verifyCp437EncodedNames(singletonList(CP437_FILE_NAME));
  }

  @Test
  public void testRenameFileKeepsNamesOfOtherEntriesWithoutUtf8Flag() throws IOException {
    createZipWithCp437EncodedNames();

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.renameFile("other.txt", "renamed.txt");
    }

    verifyCp437EncodedNames(Arrays.asList(CP437_FILE_NAME, "renamed.txt"));
  }

  @Test
  public void testAddStreamKeepsNamesOfEntriesWithoutUtf8Flag() throws IOException {
    createZipWithCp437EncodedNames();

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      ZipParameters zipParameters = new ZipParameters();
      zipParameters.setFileNameInZip("added.txt");
      zipFile.addStream(new ByteArrayInputStream("added".getBytes()), zipParameters);
    }

    verifyCp437EncodedNames(Arrays.asList(CP437_FILE_NAME, "other.txt", "added.txt"));
  }

  @Test
  public void testRenameEntryWithoutUtf8FlagToNameOutsideCp437() throws IOException {
    createZipWithCp437EncodedNames();
    String newFileName = "\u65e5\u672c\u8a9e.txt";

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.renameFile(CP437_FILE_NAME, newFileName);
    }

    try (java.util.zip.ZipFile jdkZipFile = new java.util.zip.ZipFile(generatedZipFile, InternalZipConstants.CHARSET_UTF_8)) {
      assertThat(jdkZipFile.getEntry(newFileName)).isNotNull();
    }
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getFileHeader(newFileName).isFileNameUTF8Encoded()).isTrue();
      verifyEntryContent(zipFile, newFileName, CP437_FILE_NAME);
      verifyEntryContent(zipFile, "other.txt", "other.txt");
    }
    try (ZipInputStream zipInputStream = new ZipInputStream(new FileInputStream(generatedZipFile))) {
      assertThat(zipInputStream.getNextEntry().getFileName()).isEqualTo(newFileName);
    }
  }

  private void createZipWithCp437EncodedNames() throws IOException {
    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      zipFile.setCharset(Charset.forName("Cp437"));
      for (String fileName : Arrays.asList(CP437_FILE_NAME, "other.txt")) {
        ZipParameters zipParameters = new ZipParameters();
        zipParameters.setFileNameInZip(fileName);
        zipFile.addStream(new ByteArrayInputStream(fileName.getBytes(InternalZipConstants.CHARSET_UTF_8)), zipParameters);
      }
    }

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      assertThat(zipFile.getFileHeader(CP437_FILE_NAME).isFileNameUTF8Encoded()).isFalse();
    }
  }

  private void verifyCp437EncodedNames(List<String> expectedFileNames) throws IOException {
    // central directory, as read by another implementation
    List<String> namesInCentralDirectory = new ArrayList<>();
    try (java.util.zip.ZipFile jdkZipFile = new java.util.zip.ZipFile(generatedZipFile, Charset.forName("Cp437"))) {
      Collections.list(jdkZipFile.entries()).forEach(entry -> namesInCentralDirectory.add(entry.getName()));
    }
    assertThat(namesInCentralDirectory).containsExactlyInAnyOrderElementsOf(expectedFileNames);

    // local file headers
    List<String> namesInLocalFileHeaders = new ArrayList<>();
    try (ZipInputStream zipInputStream = new ZipInputStream(new FileInputStream(generatedZipFile))) {
      LocalFileHeader localFileHeader;
      while ((localFileHeader = zipInputStream.getNextEntry()) != null) {
        namesInLocalFileHeaders.add(localFileHeader.getFileName());
      }
    }
    assertThat(namesInLocalFileHeaders).containsExactlyInAnyOrderElementsOf(expectedFileNames);

    try (ZipFile zipFile = new ZipFile(generatedZipFile)) {
      for (String expectedFileName : expectedFileNames) {
        assertThat(zipFile.getFileHeader(expectedFileName)).isNotNull();
      }
      verifyEntryContent(zipFile, CP437_FILE_NAME, CP437_FILE_NAME);
    }
  }

  private void verifyEntryContent(ZipFile zipFile, String fileName, String expectedContent) throws IOException {
    try (InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader(fileName))) {
      ByteArrayOutputStream content = new ByteArrayOutputStream();
      byte[] buffer = new byte[512];
      int readLength;
      while ((readLength = inputStream.read(buffer)) != -1) {
        content.write(buffer, 0, readLength);
      }
      assertThat(new String(content.toByteArray(), InternalZipConstants.CHARSET_UTF_8)).isEqualTo(expectedContent);
    }
  }

  private void verifyLastModifiedFileTime(ZipFile zipFile, String entryNameInZipToVerify,
                                          long expectedLastModifiedTimeInMillis) throws IOException {
    FileHeader fileHeader = zipFile.getFileHeader(entryNameInZipToVerify);
    assertThat(fileHeader.getLastModifiedTimeEpoch()).isEqualTo(expectedLastModifiedTimeInMillis);
    assertThat(fileHeader.getLastModifiedTime()).isEqualTo(epochToExtendedDosTime(expectedLastModifiedTimeInMillis));
    zipFile.extractAll(outputFolder.getPath());
    File extractedFile = Paths.get(outputFolder.getPath(), entryNameInZipToVerify).toFile();
    assertThat(extractedFile.exists()).isTrue();
    assertThat(extractedFile.lastModified()).isEqualTo(expectedLastModifiedTimeInMillis);
  }
}
