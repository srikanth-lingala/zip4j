package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.testutils.CraftedZip;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

import static net.lingala.zip4j.testutils.CraftedZip.STORE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

public class OverlappingEntriesIT extends AbstractIT {

  private static final byte[] INNER_CONTENT = "content of the inner entry".getBytes();

  @Test
  public void rejectsEntryStartingInsideTheDataOfAnotherEntry() throws IOException {
    byte[] innerRecord = innerRecord();
    File zip = new CraftedZip()
        .addEntry("a", STORE, innerRecord, innerRecord.length, innerRecord.length)
        .addCentralEntry("b", STORE, INNER_CONTENT, INNER_CONTENT.length, INNER_CONTENT.length, 31)
        .writeTo(temporaryFolder.newFile("quoted-overlap.zip"));

    try {
      new ZipFile(zip).getFileHeaders();
      fail("Expected ZipException for overlapping entries");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("data of entry a overlaps entry b");
    }
  }

  @Test
  public void rejectsStoredEntryReadingBeyondItsCompressedSize() throws IOException {
    // The compressed size hides the overlap, but a stored entry is read by its uncompressed size
    byte[] innerRecord = innerRecord();
    File zip = new CraftedZip()
        .addEntry("a", STORE, innerRecord, 1, innerRecord.length)
        .addCentralEntry("b", STORE, INNER_CONTENT, INNER_CONTENT.length, INNER_CONTENT.length, 31)
        .writeTo(temporaryFolder.newFile("stored-overlap.zip"));

    try {
      new ZipFile(zip).extractAll(outputFolder.getPath());
      fail("Expected ZipException for a stored entry larger than its compressed size");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("is larger than its compressed size");
    }

    assertThat(new File(outputFolder, "a")).doesNotExist();
  }

  private byte[] innerRecord() throws IOException {
    ByteArrayOutputStream record = new ByteArrayOutputStream();
    record.write(CraftedZip.localRecord("b", STORE, INNER_CONTENT, INNER_CONTENT.length, INNER_CONTENT.length));
    record.write(INNER_CONTENT);
    return record.toByteArray();
  }
}
