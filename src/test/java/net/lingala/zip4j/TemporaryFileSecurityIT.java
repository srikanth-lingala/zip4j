package net.lingala.zip4j;

import net.lingala.zip4j.model.ZipParameters;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

import static net.lingala.zip4j.testutils.TestUtils.getTestFileFromResources;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Modifying an archive copies it to a temporary file next to it. Another user who can write to that directory must
 * not be able to redirect that copy to a path of their choice by planting a symlink at the temporary file's name.
 */
public class TemporaryFileSecurityIT extends AbstractIT {

  private static final int NUMBER_OF_CANDIDATE_TEMPORARY_NAMES = 10000;

  @Test
  public void removeFileDoesNotWriteThroughAPlantedSymlink() throws IOException {
    File archive = createArchiveInSharedDirectory();
    File plantedFile = plantSymlinksForAllCandidateTemporaryNames(archive);

    new ZipFile(archive).removeFile("sample_text1.txt");

    assertThat(plantedFile).doesNotExist();
  }

  @Test
  public void renameFileDoesNotWriteThroughAPlantedSymlink() throws IOException {
    File archive = createArchiveInSharedDirectory();
    File plantedFile = plantSymlinksForAllCandidateTemporaryNames(archive);

    new ZipFile(archive).renameFile("sample_text1.txt", "renamed.txt");

    assertThat(plantedFile).doesNotExist();
  }

  private File createArchiveInSharedDirectory() throws IOException {
    File sharedDirectory = temporaryFolder.newFolder("shared");
    File archive = new File(sharedDirectory, "archive.zip");
    ZipFile zipFile = new ZipFile(archive);
    zipFile.addFiles(Collections.singletonList(getTestFileFromResources("sample_text1.txt")), new ZipParameters());
    zipFile.addFiles(Collections.singletonList(getTestFileFromResources("sample.pdf")), new ZipParameters());
    return archive;
  }

  private File plantSymlinksForAllCandidateTemporaryNames(File archive) throws IOException {
    Path target = temporaryFolder.newFolder("outside").toPath().resolve("planted.zip");

    for (int i = 0; i < NUMBER_OF_CANDIDATE_TEMPORARY_NAMES; i++) {
      Files.createSymbolicLink(Paths.get(archive.getPath() + i), target);
    }

    return target.toFile();
  }
}
