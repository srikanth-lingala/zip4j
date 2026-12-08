package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.UnzipParameters;
import net.lingala.zip4j.model.ZipParameters;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

public class ExtractionLimitsIT extends AbstractIT {

  private static final int ENTRY_SIZE = 100_000;

  @Test
  public void extractAllRejectsTooManyEntries() throws IOException {
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setMaxEntryCount(1);

    assertExtractAllIsRejected(unzipParameters, "Number of entries to extract (2) exceeds the limit of 1");
  }

  @Test
  public void extractAllRejectsTooLargeTotalSize() throws IOException {
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setMaxTotalUncompressedSize(2 * ENTRY_SIZE - 1);

    assertExtractAllIsRejected(unzipParameters, "Total uncompressed size");
  }

  @Test
  public void extractAllRejectsTooHighCompressionRatio() throws IOException {
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setMaxCompressionRatio(100);

    assertExtractAllIsRejected(unzipParameters, "Compression ratio of entry first.bin");
  }

  @Test
  public void extractAllSucceedsAtExactlyTheLimits() throws IOException {
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setMaxEntryCount(2);
    unzipParameters.setMaxTotalUncompressedSize(2 * ENTRY_SIZE);
    unzipParameters.setMaxCompressionRatio(2000);

    createZipWithTwoEntries().extractAll(outputFolder.getPath(), unzipParameters);

    assertThat(new File(outputFolder, "first.bin")).hasSize(ENTRY_SIZE);
    assertThat(new File(outputFolder, "second.bin")).hasSize(ENTRY_SIZE);
  }

  @Test
  public void extractFileOnlyCountsTheExtractedEntry() throws IOException {
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setMaxEntryCount(1);
    unzipParameters.setMaxTotalUncompressedSize(ENTRY_SIZE);

    createZipWithTwoEntries().extractFile("second.bin", outputFolder.getPath(), unzipParameters);

    assertThat(new File(outputFolder, "second.bin")).hasSize(ENTRY_SIZE);
  }

  @Test
  public void extractFileRejectsTooLargeEntry() throws IOException {
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setMaxTotalUncompressedSize(ENTRY_SIZE - 1);

    try {
      createZipWithTwoEntries().extractFile("second.bin", outputFolder.getPath(), unzipParameters);
      fail("Expected ZipException");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("Total uncompressed size");
    }

    assertThat(new File(outputFolder, "second.bin")).doesNotExist();
  }

  private void assertExtractAllIsRejected(UnzipParameters unzipParameters, String expectedMessage) throws IOException {
    try {
      createZipWithTwoEntries().extractAll(outputFolder.getPath(), unzipParameters);
      fail("Expected ZipException");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains(expectedMessage);
    }

    assertThat(new File(outputFolder, "first.bin")).doesNotExist();
  }

  private ZipFile createZipWithTwoEntries() throws IOException {
    ZipFile zipFile = new ZipFile(generatedZipFile);
    for (String fileName : new String[] {"first.bin", "second.bin"}) {
      ZipParameters zipParameters = new ZipParameters();
      zipParameters.setFileNameInZip(fileName);
      zipFile.addStream(new ByteArrayInputStream(new byte[ENTRY_SIZE]), zipParameters);
    }
    return zipFile;
  }
}
