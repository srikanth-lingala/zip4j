package net.lingala.zip4j;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.UnzipParameters;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.ZipParameters.SymbolicLinkAction;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;

import static net.lingala.zip4j.testutils.TestUtils.getTestFileFromResources;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Regression tests for Finding 1 — Critical RCE: a crafted symlink entry (or a
 * regular-file entry colliding with an already-extracted symlink) allowed an
 * arbitrary file write outside the extraction root via the {@code getCanonicalPath()}
 * / symlink bypass in {@code extractAll}.
 *
 * The fix in {@link net.lingala.zip4j.tasks.AbstractExtractFileTask} closes two defects:
 * <ol>
 *   <li><b>Symlink target escape</b> — {@code createSymLink} rejects absolute targets and
 *       normalizes relative targets against the canonical extraction root, refusing any
 *       target that resolves outside it.</li>
 *   <li><b>Write-through an existing symlink</b> — the regular-file branch refuses to
 *       extract onto a path that is already a symlink, so a symlink entry followed by a
 *       same-named regular-file entry cannot be used to write through the link.</li>
 * </ol>
 *
 * Each test asserts both that extraction is rejected with a {@link ZipException} and that
 * nothing was written outside (or through) the extraction root.
 */
public class SymlinkExtractionSecurityIT extends AbstractIT {

  // --- Defect 1: symlink target must not escape the extraction root ---------

  @Test
  public void extractAllRejectsSymlinkWithAbsolutePathTarget() throws IOException {
    // A real file outside the extraction root that the attacker points the link at.
    File secretOutsideRoot = temporaryFolder.newFile("outside-secret.txt");

    ZipFile zipFile = createArchiveWithSymlink("evil-abs.link", secretOutsideRoot.getAbsolutePath());

    try {
      zipFile.extractAll(outputFolder.getPath());
      fail("Expected ZipException: an absolute symlink target must be rejected");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("absolute path outside the target directory");
    }

    // The link must not have been materialised inside the extraction root.
    assertThat(linkExists("evil-abs.link")).isFalse();
  }

  @Test
  public void extractAllRejectsSymlinkWithRelativeTargetThatEscapesRoot() throws IOException {
    // A relative target that climbs out of the extraction root (../ escape).
    String escapingTarget = "../escape-" + System.nanoTime();

    ZipFile zipFile = createArchiveWithSymlink("evil-rel.link", escapingTarget);

    try {
      zipFile.extractAll(outputFolder.getPath());
      fail("Expected ZipException: a relative symlink target escaping the root must be rejected");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("breaks out of the target directory");
    }

    assertThat(linkExists("evil-rel.link")).isFalse();
  }

  // --- Defect 2: must not write a regular file through an existing symlink ---

  @Test
  public void extractAllRefusesToWriteRegularFileThroughAnExistingSymlink() throws IOException {
    // Archive carries a regular file whose name will collide with a symlink already
    // present at the output path. Pre-fix, extraction wrote THROUGH the symlink.
    File source = getTestFileFromResources("sample_text1.txt");
    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFile(source); // in-zip entry name: "sample_text1.txt"

    Files.createDirectories(outputFolder.toPath());

    // The in-root file the planted symlink points at; it must stay untouched.
    File pointee = new File(outputFolder, "pointee.txt");
    Files.write(pointee.toPath(), "original".getBytes(StandardCharsets.UTF_8));

    // Plant an in-root symlink at the exact path the regular-file entry will target.
    // Keeping the target in-root lets it pass the zip-slip canonical check, so the
    // extraction reaches — and must be stopped by — the existing-symlink guard.
    Path planted = Paths.get(outputFolder.getPath(), "sample_text1.txt");
    Files.createSymbolicLink(planted, Paths.get("pointee.txt"));

    try {
      zipFile.extractAll(outputFolder.getPath());
      fail("Expected ZipException: must not extract a regular file onto an existing symlink");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("existing symlink");
    }

    // No write-through: the pointed-at file is unchanged.
    assertThat(new String(Files.readAllBytes(pointee.toPath()), StandardCharsets.UTF_8))
        .isEqualTo("original");
  }

  @Test
  public void extractAllRejectsChainedSymlinksThatEscapeRoot() throws IOException {
    // "b -> a/.." looks like it stays in the root, but resolves to the root's parent once "a -> ." exists
    createArchiveWithSymlink("a", ".");
    ZipFile zipFile = createArchiveWithSymlink("b", "a/..");

    try {
      zipFile.extractAll(outputFolder.getPath());
      fail("Expected ZipException: chained symlinks escaping the root must be rejected");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("breaks out of the target directory");
    }

    assertThat(linkExists("b")).isFalse();
  }

  @Test
  public void extractAllAllowsRelativeSymlinkWhenOutputPathContainsASymlink() throws IOException {
    ZipFile zipFile = createArchiveWithSymlink("good.link", "target.txt");
    Files.createDirectories(outputFolder.toPath());
    Path aliasOfOutputFolder = Paths.get(temporaryFolder.getRoot().getAbsolutePath(), "output-alias");
    Files.createSymbolicLink(aliasOfOutputFolder, outputFolder.toPath().toAbsolutePath());

    zipFile.extractAll(aliasOfOutputFolder.toString());

    assertThat(linkExists("good.link")).isTrue();
  }

  @Test
  public void extractAllWithOptInStillRefusesToWriteThroughAnOutsideSymlink() throws IOException {
    File outsideTarget = new File(temporaryFolder.getRoot(), "outside-target.txt");
    UnzipParameters unzipParameters = new UnzipParameters();
    unzipParameters.setAllowSymbolicLinksOutsideOutputDirectory(true);
    createArchiveWithSymlink("sample_text1.txt", outsideTarget.getAbsolutePath())
        .extractAll(outputFolder.getPath(), unzipParameters);
    assertThat(linkExists("sample_text1.txt")).isTrue();

    ZipFile regularFileZip = new ZipFile(new File(temporaryFolder.getRoot(), "regular.zip"));
    regularFileZip.addFile(getTestFileFromResources("sample_text1.txt"));

    try {
      regularFileZip.extractAll(outputFolder.getPath(), unzipParameters);
      fail("Expected ZipException: must not write through a symlink even when outside symlinks are allowed");
    } catch (ZipException e) {
      assertThat(e.getMessage()).contains("existing symlink");
    }

    assertThat(outsideTarget).doesNotExist();
  }

  // --- helpers --------------------------------------------------------------

  /**
   * Builds an archive containing a single symlink entry whose stored target is
   * {@code target} verbatim (absolute or relative), using {@link SymbolicLinkAction#INCLUDE_LINK_ONLY}
   * so the linked file itself is not added and a dangling/escaping target is permitted.
   */
  private ZipFile createArchiveWithSymlink(String linkName, String target) throws IOException {
    Path linkOnDisk = Paths.get(temporaryFolder.getRoot().getAbsolutePath(), linkName);
    Files.deleteIfExists(linkOnDisk);
    Files.createSymbolicLink(linkOnDisk, Paths.get(target));

    ZipFile zipFile = new ZipFile(generatedZipFile);
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setSymbolicLinkAction(SymbolicLinkAction.INCLUDE_LINK_ONLY);
    zipFile.addFile(linkOnDisk.toFile(), zipParameters);
    return zipFile;
  }

  /** True iff a file/symlink (even a dangling one) exists at outputFolder/name. */
  private boolean linkExists(String name) {
    return Files.exists(Paths.get(outputFolder.getPath(), name), LinkOption.NOFOLLOW_LINKS);
  }
}
