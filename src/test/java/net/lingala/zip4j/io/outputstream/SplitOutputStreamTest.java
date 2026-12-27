package net.lingala.zip4j.io.outputstream;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionMethod;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Random;

import static net.lingala.zip4j.util.InternalZipConstants.MIN_SPLIT_LENGTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class SplitOutputStreamTest {

  @Rule
  public TemporaryFolder temporaryFolder = new TemporaryFolder();

  @Test
  public void testOversizedBufferDoesNotStartAnotherSplitFile() throws IOException {
    File zipFile = new File(temporaryFolder.getRoot(), "test.zip");
    try (SplitOutputStream outputStream = new SplitOutputStream(zipFile, MIN_SPLIT_LENGTH)) {
      assertThatThrownBy(() -> outputStream.checkBufferSizeAndStartNextSplitFile((int) MIN_SPLIT_LENGTH + 1))
          .isInstanceOf(ZipException.class)
          .hasMessageContaining("exceeds split length");
      assertThat(outputStream.getCurrentSplitFileCounter()).isZero();
      assertThat(new File(temporaryFolder.getRoot(), "test.z01")).doesNotExist();
    }
  }

  @Test
  public void testBufferAtSplitLengthFitsAfterRollover() throws IOException {
    File zipFile = new File(temporaryFolder.getRoot(), "test.zip");
    try (SplitOutputStream outputStream = new SplitOutputStream(zipFile, MIN_SPLIT_LENGTH)) {
      assertThat(outputStream.checkBufferSizeAndStartNextSplitFile((int) MIN_SPLIT_LENGTH)).isFalse();
      outputStream.write(new byte[1]);
      assertThat(outputStream.checkBufferSizeAndStartNextSplitFile((int) MIN_SPLIT_LENGTH)).isTrue();
      assertThat(outputStream.checkBufferSizeAndStartNextSplitFile((int) MIN_SPLIT_LENGTH)).isFalse();
    }
  }

  @Test
  public void testNonSplitStreamAcceptsLargeBufferSize() throws IOException {
    try (SplitOutputStream outputStream = new SplitOutputStream(temporaryFolder.newFile())) {
      assertThat(outputStream.checkBufferSizeAndStartNextSplitFile(Integer.MAX_VALUE)).isFalse();
    }
  }

  @Test
  public void testWriteLargerThanSplitLengthIsSpreadOverSplitFiles() throws IOException {
    byte[] content = randomBytes(MIN_SPLIT_LENGTH * 2 + 100);
    File zipFile = new File(temporaryFolder.getRoot(), "test.zip");
    try (SplitOutputStream outputStream = new SplitOutputStream(zipFile, MIN_SPLIT_LENGTH)) {
      outputStream.write(new byte[10]);
      outputStream.write(content);
      assertThat(outputStream.getCurrentSplitFileCounter()).isEqualTo(2);
    }

    ByteArrayOutputStream actual = new ByteArrayOutputStream();
    for (String name : new String[] {"test.z01", "test.z02", "test.zip"}) {
      byte[] part = Files.readAllBytes(new File(temporaryFolder.getRoot(), name).toPath());
      assertThat(part.length).isLessThanOrEqualTo(MIN_SPLIT_LENGTH);
      actual.write(part);
    }
    assertThat(actual.toByteArray()).startsWith(new byte[10]).endsWith(content).hasSize(content.length + 10);
  }

  @Test
  public void testShortWriteIsSpreadOverSplitFiles() throws IOException {
    File zipFile = new File(temporaryFolder.getRoot(), "test.zip");
    try (SplitOutputStream outputStream = new SplitOutputStream(zipFile, MIN_SPLIT_LENGTH)) {
      outputStream.write(new byte[MIN_SPLIT_LENGTH - 1]);
      outputStream.write(new byte[] {1, 2});
    }

    assertThat(new File(temporaryFolder.getRoot(), "test.z01")).hasSize(MIN_SPLIT_LENGTH);
    assertThat(zipFile).hasBinaryContent(new byte[] {2});
  }

  @Test
  public void testHeaderIsNotSpreadOverSplitFiles() throws IOException {
    byte[] header = new byte[] {'P', 'K', 3, 4, 20, 0};
    File zipFile = new File(temporaryFolder.getRoot(), "test.zip");
    try (SplitOutputStream outputStream = new SplitOutputStream(zipFile, MIN_SPLIT_LENGTH)) {
      outputStream.write(new byte[MIN_SPLIT_LENGTH - 5]);
      outputStream.write(header);
    }

    assertThat(new File(temporaryFolder.getRoot(), "test.z01")).hasSize(MIN_SPLIT_LENGTH - 5);
    assertThat(zipFile).hasBinaryContent(header);
  }

  @Test
  public void testBufferSizeLargerThanSplitLengthKeepsSplitLength() throws IOException {
    byte[] content = randomBytes(MIN_SPLIT_LENGTH * 5);
    File fileToAdd = new File(temporaryFolder.getRoot(), "content.bin");
    Files.write(fileToAdd.toPath(), content);

    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setCompressionMethod(CompressionMethod.STORE);
    File outputDirectory = temporaryFolder.newFolder("output");
    File splitZipFile = new File(temporaryFolder.newFolder("split"), "test.zip");
    try (ZipFile zipFile = new ZipFile(splitZipFile)) {
      zipFile.setBufferSize(MIN_SPLIT_LENGTH * 4);
      zipFile.createSplitZipFile(Collections.singletonList(fileToAdd), zipParameters, true, MIN_SPLIT_LENGTH);

      assertThat(zipFile.getSplitZipFiles()).hasSize(6);
      for (File splitFile : zipFile.getSplitZipFiles()) {
        assertThat(splitFile.length()).isLessThanOrEqualTo(MIN_SPLIT_LENGTH);
      }
    }
    try (ZipFile zipFile = new ZipFile(splitZipFile)) {
      zipFile.extractAll(outputDirectory.getPath());
    }
    assertThat(new File(outputDirectory, "content.bin")).hasBinaryContent(content);
  }

  private byte[] randomBytes(int size) {
    byte[] bytes = new byte[size];
    new Random(1).nextBytes(bytes);
    return bytes;
  }
}
