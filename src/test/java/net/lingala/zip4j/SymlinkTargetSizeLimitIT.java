package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.ZipParameters.SymbolicLinkAction;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Regression test for Finding 3 — Allocation DoS: {@code AbstractExtractFileTask.readCompleteEntry}
 * did {@code new byte[(int) fileHeader.getUncompressedSize()]} for a symlink entry using the
 * attacker-controlled uncompressed size straight from the central directory, with no upper bound. A
 * symlink entry declaring a multi-GiB target forces an outsized allocation during {@code extractAll}.
 *
 * <p>The fix caps a symlink target at {@code MAX_SYMLINK_TARGET_LENGTH} (64&nbsp;KiB) and rejects
 * non-positive sizes, throwing a {@link ZipException} before allocating.
 *
 * <p>The malicious archive is produced by building a structurally valid single-symlink archive with
 * zip4j (a small, real target), then rewriting the central-directory file header's uncompressed-size
 * field to exceed the cap — this is the field {@code readCompleteEntry} reads, since extraction
 * iterates the central-directory headers. The local file header is left untouched (extraction only
 * compares file names between the two), so the archive still parses and reaches the guard.
 */
public class SymlinkTargetSizeLimitIT extends AbstractIT {

  private static final int MAX_SYMLINK_TARGET_LENGTH = 65536;

  // End-of-central-directory record: 22 bytes when there is no archive comment.
  private static final int EOCD_SIZE = 22;
  private static final int EOCD_SIGNATURE = 0x06054b50;
  private static final int EOCD_CD_OFFSET_FIELD = 16; // offset within the EOCD of the "offset of CD" field

  private static final int CD_FILE_HEADER_SIGNATURE = 0x02014b50;
  private static final int CD_UNCOMPRESSED_SIZE_OFFSET = 24; // offset within a CD file header of the uncompressed size

  @Test
  public void extractAllRejectsSymlinkEntryDeclaringOversizedTarget() throws IOException {
    createArchiveWithSymlink("evil.link", "target.txt");

    long oversized = MAX_SYMLINK_TARGET_LENGTH + 1L; // 65537
    setCentralDirectoryUncompressedSize(generatedZipFile, oversized);

    try {
      new ZipFile(generatedZipFile).extractAll(outputFolder.getPath());
      fail("Expected ZipException: a symlink target above the size cap must be rejected before allocation");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("Invalid symlink target size");
    }

    // The link must not have been materialised in the extraction root.
    assertThat(linkExists("evil.link")).isFalse();
  }

  @Test
  public void extractAllStillExtractsNormalSizedSymlink() throws IOException {
    createArchiveWithSymlink("good.link", "target.txt");

    new ZipFile(generatedZipFile).extractAll(outputFolder.getPath());

    // A normal, small symlink target is unaffected by the cap and is still extracted.
    assertThat(linkExists("good.link")).isTrue();
  }

  // --- helpers --------------------------------------------------------------

  /**
   * Builds an archive containing a single symlink entry whose stored target is {@code target}
   * verbatim, using {@link SymbolicLinkAction#INCLUDE_LINK_ONLY} so the linked file itself is not
   * added and a dangling target is permitted.
   */
  private void createArchiveWithSymlink(String linkName, String target) throws IOException {
    Path linkOnDisk = Paths.get(temporaryFolder.getRoot().getAbsolutePath(), linkName);
    Files.deleteIfExists(linkOnDisk);
    Files.createSymbolicLink(linkOnDisk, Paths.get(target));

    ZipFile zipFile = new ZipFile(generatedZipFile);
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setSymbolicLinkAction(SymbolicLinkAction.INCLUDE_LINK_ONLY);
    zipFile.addFile(linkOnDisk.toFile(), zipParameters);
  }

  /**
   * Rewrites the uncompressed-size field of the (single) central-directory file header. Locates the
   * central directory via the EOCD record at the end of the file — valid because zip4j writes no
   * archive comment and the small archive is not zip64.
   */
  private void setCentralDirectoryUncompressedSize(File zip, long uncompressedSize) throws IOException {
    try (RandomAccessFile raf = new RandomAccessFile(zip, "rw")) {
      long eocdOffset = raf.length() - EOCD_SIZE;
      raf.seek(eocdOffset);
      assertThat(readIntLE(raf)).as("EOCD signature at end of archive").isEqualTo(EOCD_SIGNATURE);

      raf.seek(eocdOffset + EOCD_CD_OFFSET_FIELD);
      long cdOffset = readIntLE(raf) & 0xFFFFFFFFL;

      raf.seek(cdOffset);
      assertThat(readIntLE(raf)).as("central directory file header signature").isEqualTo(CD_FILE_HEADER_SIGNATURE);

      raf.seek(cdOffset + CD_UNCOMPRESSED_SIZE_OFFSET);
      writeIntLE(raf, (int) uncompressedSize);
    }
  }

  private static int readIntLE(RandomAccessFile raf) throws IOException {
    int b0 = raf.read();
    int b1 = raf.read();
    int b2 = raf.read();
    int b3 = raf.read();
    return (b0 & 0xFF) | ((b1 & 0xFF) << 8) | ((b2 & 0xFF) << 16) | ((b3 & 0xFF) << 24);
  }

  private static void writeIntLE(RandomAccessFile raf, int value) throws IOException {
    raf.write(value & 0xFF);
    raf.write((value >>> 8) & 0xFF);
    raf.write((value >>> 16) & 0xFF);
    raf.write((value >>> 24) & 0xFF);
  }

  /** True iff a file/symlink (even a dangling one) exists at outputFolder/name. */
  private boolean linkExists(String name) {
    return Files.exists(Paths.get(outputFolder.getPath(), name), LinkOption.NOFOLLOW_LINKS);
  }
}
