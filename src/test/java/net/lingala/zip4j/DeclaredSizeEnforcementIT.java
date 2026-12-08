package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.io.inputstream.ZipInputStream;
import net.lingala.zip4j.testutils.CraftedZip;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import static net.lingala.zip4j.testutils.CraftedZip.DEFLATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

public class DeclaredSizeEnforcementIT extends AbstractIT {

  private static final String ENTRY_NAME = "payload.bin";
  private static final int ACTUAL_SIZE = 500_000;
  private static final int DECLARED_SIZE = 10;

  @Test
  public void extractAllRejectsEntryLargerThanDeclared() throws IOException {
    ZipFile zipFile = new ZipFile(createZipWithUnderstatedSize());

    try {
      zipFile.extractAll(outputFolder.getPath());
      fail("Expected ZipException for an entry larger than declared");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("larger than its declared size");
    }

    assertThat(new File(outputFolder, ENTRY_NAME)).doesNotExist();
  }

  @Test
  public void getInputStreamRejectsEntryLargerThanDeclared() throws IOException {
    ZipFile zipFile = new ZipFile(createZipWithUnderstatedSize());

    try (InputStream inputStream = zipFile.getInputStream(zipFile.getFileHeader(ENTRY_NAME))) {
      assertReadingStopsAtDeclaredSize(inputStream);
    }
  }

  @Test
  public void zipInputStreamRejectsEntryLargerThanDeclared() throws IOException {
    try (ZipInputStream inputStream = new ZipInputStream(new FileInputStream(createZipWithUnderstatedSize()))) {
      inputStream.getNextEntry();
      assertReadingStopsAtDeclaredSize(inputStream);
    }
  }

  private void assertReadingStopsAtDeclaredSize(InputStream inputStream) throws IOException {
    byte[] buffer = new byte[4];
    int totalRead = 0;
    try {
      int readLength;
      while ((readLength = inputStream.read(buffer)) != -1) {
        totalRead += readLength;
      }
      fail("Expected ZipException for an entry larger than declared");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("larger than its declared size");
    }
    assertThat(totalRead).isLessThanOrEqualTo(DECLARED_SIZE);
  }

  private File createZipWithUnderstatedSize() throws IOException {
    byte[] content = new byte[ACTUAL_SIZE];
    // The compressed size is truthful, only the uncompressed size is understated
    int compressedSize = CraftedZip.deflate(content).length;
    return new CraftedZip()
        .addEntry(ENTRY_NAME, DEFLATE, content, compressedSize, DECLARED_SIZE)
        .writeTo(temporaryFolder.newFile("understated-size.zip"));
  }
}
