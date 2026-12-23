package net.lingala.zip4j;

import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.ZipParameters.SymbolicLinkAction;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assume.assumeFalse;

public class ExtractDirectoryAttributesIT extends AbstractIT {

  private static final FileTime OLD_TIME = FileTime.fromMillis(1500000000000L);

  private Path sourceDirectory;
  private Path sourceSubDirectory;
  private Path extractedDirectory;
  private Path extractedSubDirectory;

  @Before
  public void createSourceDirectories() throws IOException {
    assumeFalse(System.getProperty("os.name").toLowerCase().contains("win"));

    sourceDirectory = temporaryFolder.newFolder("read-only").toPath();
    sourceSubDirectory = Files.createDirectory(sourceDirectory.resolve("sub"));
    extractedDirectory = Paths.get(outputFolder.getPath(), "read-only");
    extractedSubDirectory = extractedDirectory.resolve("sub");
    Files.write(sourceDirectory.resolve("a.txt"), "a".getBytes(StandardCharsets.UTF_8));
    Files.write(sourceSubDirectory.resolve("b.txt"), "b".getBytes(StandardCharsets.UTF_8));
  }

  @After
  public void makeDirectoriesWritable() throws IOException {
    // otherwise the temporary folder cannot be deleted
    for (Path directory : new Path[] {sourceDirectory, sourceSubDirectory, extractedDirectory, extractedSubDirectory}) {
      if (directory != null && Files.isDirectory(directory)) {
        setPermissions(directory, "rwxr-xr-x");
      }
    }
  }

  @Test
  public void extractAllExtractsFilesInReadOnlyDirectories() throws IOException {
    createZipWithReadOnlyDirectories().extractAll(outputFolder.getPath());

    verifyExtractedDirectories();
  }

  @Test
  public void extractFileExtractsFilesInReadOnlyDirectories() throws IOException {
    createZipWithReadOnlyDirectories().extractFile("read-only/", outputFolder.getPath());

    verifyExtractedDirectories();
  }

  @Test
  public void extractAllDoesNotApplyDirectoryAttributesThroughASymlinkThatReplacedTheDirectory() throws IOException {
    Path target = Files.createDirectories(Paths.get(outputFolder.getPath(), "target"));
    setPermissions(target, "rwx------");
    Path replaced = temporaryFolder.newFolder("replaced").toPath();
    setPermissions(replaced, "rwxrwxrwx");
    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFolder(replaced.toFile());
    Files.delete(replaced);
    Files.createSymbolicLink(replaced, Paths.get("target"));
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setSymbolicLinkAction(SymbolicLinkAction.INCLUDE_LINK_ONLY);
    zipFile.addFile(replaced.toFile(), zipParameters);

    zipFile.extractAll(outputFolder.getPath());

    assertThat(Files.isSymbolicLink(Paths.get(outputFolder.getPath(), "replaced"))).isTrue();
    assertThat(getPermissions(target)).isEqualTo("rwx------");
  }

  private ZipFile createZipWithReadOnlyDirectories() throws IOException {
    for (Path directory : new Path[] {sourceSubDirectory, sourceDirectory}) {
      Files.setLastModifiedTime(directory, OLD_TIME);
      setPermissions(directory, "r-xr-xr-x");
    }

    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFolder(sourceDirectory.toFile());
    return zipFile;
  }

  private void verifyExtractedDirectories() throws IOException {
    assertThat(new File(extractedDirectory.toFile(), "a.txt")).hasContent("a");
    assertThat(new File(extractedSubDirectory.toFile(), "b.txt")).hasContent("b");
    for (Path directory : new Path[] {extractedDirectory, extractedSubDirectory}) {
      assertThat(getPermissions(directory)).isEqualTo("r-xr-xr-x");
      assertThat(Files.getLastModifiedTime(directory)).isEqualTo(OLD_TIME);
    }
  }

  private void setPermissions(Path path, String permissions) throws IOException {
    Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(permissions));
  }

  private String getPermissions(Path path) throws IOException {
    return PosixFilePermissions.toString(Files.getPosixFilePermissions(path));
  }
}
