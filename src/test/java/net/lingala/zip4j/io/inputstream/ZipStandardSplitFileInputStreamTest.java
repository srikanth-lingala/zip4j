package net.lingala.zip4j.io.inputstream;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionMethod;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Random;

import static net.lingala.zip4j.util.InternalZipConstants.MIN_SPLIT_LENGTH;
import static org.assertj.core.api.Assertions.assertThat;

public class ZipStandardSplitFileInputStreamTest {

  @Rule
  public TemporaryFolder temporaryFolder = new TemporaryFolder();

  @Test
  public void testReadWithOffsetOverSplitFiles() throws IOException {
    try (ZipStandardSplitFileInputStream inputStream = openSplitFiles(new byte[] {1, 2, 3}, new byte[] {4, 5, 6})) {
      byte[] b = new byte[8];
      assertThat(inputStream.read(b, 2, 5)).isEqualTo(5);
      assertThat(b).containsExactly(0, 0, 1, 2, 3, 4, 5, 0);
    }
  }

  @Test
  public void testReadReturnsUnsignedByte() throws IOException {
    try (ZipStandardSplitFileInputStream inputStream = openSplitFiles(new byte[] {(byte) 0xff}, new byte[] {(byte) 0x80})) {
      assertThat(inputStream.read()).isEqualTo(0xff);
      assertThat(inputStream.read()).isEqualTo(0x80);
    }
  }

  @Test
  public void testReadFullyOfStoredEntryInSplitZip() throws IOException {
    byte[] content = new byte[MIN_SPLIT_LENGTH * 3];
    new Random(1).nextBytes(content);
    File fileToAdd = temporaryFolder.newFile("content.bin");
    Files.write(fileToAdd.toPath(), content);

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setCompressionMethod(CompressionMethod.STORE);
    try (ZipFile zipFile = new ZipFile(new File(temporaryFolder.getRoot(), "test.zip"))) {
      zipFile.createSplitZipFile(Collections.singletonList(fileToAdd), zipParameters, true, MIN_SPLIT_LENGTH);

      FileHeader fileHeader = zipFile.getFileHeader("content.bin");
      byte[] actual = new byte[content.length];
      try (DataInputStream inputStream = new DataInputStream(zipFile.getInputStream(fileHeader))) {
        inputStream.readFully(actual);
        assertThat(inputStream.read()).isEqualTo(-1);
      }
      assertThat(actual).isEqualTo(content);
    }
  }

  private ZipStandardSplitFileInputStream openSplitFiles(byte[] firstPart, byte[] lastPart) throws IOException {
    Files.write(temporaryFolder.newFile("split.z01").toPath(), firstPart);
    File zipFile = temporaryFolder.newFile("split.zip");
    Files.write(zipFile.toPath(), lastPart);

    ZipStandardSplitFileInputStream inputStream = new ZipStandardSplitFileInputStream(zipFile, true, 1);
    FileHeader fileHeader = new FileHeader();
    fileHeader.setDiskNumberStart(0);
    fileHeader.setOffsetLocalHeader(0);
    inputStream.prepareExtractionForFileHeader(fileHeader);
    return inputStream;
  }
}
