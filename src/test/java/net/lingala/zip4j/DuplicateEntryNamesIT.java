package net.lingala.zip4j;

import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.testutils.CraftedZip;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

import static net.lingala.zip4j.testutils.CraftedZip.STORE;
import static org.assertj.core.api.Assertions.assertThat;

public class DuplicateEntryNamesIT extends AbstractIT {

  private static final byte[] FIRST_CONTENT = "content of the first entry".getBytes();
  private static final byte[] SECOND_CONTENT = "content of the second entry".getBytes();

  @Test
  public void lookupByNameReturnsTheEntryWhichExtractionLeavesOnDisk() throws IOException {
    File zip = new CraftedZip()
        .addEntry("a.txt", STORE, FIRST_CONTENT, FIRST_CONTENT.length, FIRST_CONTENT.length)
        .addEntry("a.txt", STORE, SECOND_CONTENT, SECOND_CONTENT.length, SECOND_CONTENT.length)
        .writeTo(temporaryFolder.newFile("duplicate-names.zip"));

    ZipFile zipFile = new ZipFile(zip);
    assertThat(zipFile.getFileHeaders()).hasSize(2);

    FileHeader fileHeader = zipFile.getFileHeader("a.txt");
    assertThat(fileHeader.getUncompressedSize()).isEqualTo(SECOND_CONTENT.length);
    assertThat(readEntry(zipFile, fileHeader)).isEqualTo(SECOND_CONTENT);

    new ZipFile(zip).extractAll(outputFolder.getPath());
    assertThat(Files.readAllBytes(new File(outputFolder, "a.txt").toPath())).isEqualTo(SECOND_CONTENT);
  }

  private byte[] readEntry(ZipFile zipFile, FileHeader fileHeader) throws IOException {
    ByteArrayOutputStream content = new ByteArrayOutputStream();
    byte[] buffer = new byte[128];

    try (InputStream inputStream = zipFile.getInputStream(fileHeader)) {
      int readLength;
      while ((readLength = inputStream.read(buffer)) != -1) {
        content.write(buffer, 0, readLength);
      }
    }

    return content.toByteArray();
  }
}
