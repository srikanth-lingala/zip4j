package net.lingala.zip4j;

import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static net.lingala.zip4j.util.FileUtils.isWindows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assume.assumeFalse;

public class AddFolderWithBackslashNamesIT extends AbstractIT {

  @Test
  public void addFolderDoesNotTurnBackslashesInNamesIntoSeparators() throws IOException {
    assumeFalse("A backslash cannot be part of a file name on Windows", isWindows());
    Path source = temporaryFolder.newFolder("source").toPath();
    Path folder = Files.createDirectory(source.resolve("..\\..\\folder"));
    Files.write(folder.resolve("file.txt"), "content".getBytes());
    ZipParameters zipParameters = new ZipParameters();
    zipParameters.setIncludeRootFolder(false);

    ZipFile zipFile = new ZipFile(generatedZipFile);
    zipFile.addFolder(source.toFile(), zipParameters);

    assertThat(fileNamesOf(zipFile)).containsExactlyInAnyOrder("..\\..\\folder/", "..\\..\\folder/file.txt");
  }

  private List<String> fileNamesOf(ZipFile zipFile) throws IOException {
    List<String> fileNames = new ArrayList<>();
    for (FileHeader fileHeader : zipFile.getFileHeaders()) {
      fileNames.add(fileHeader.getFileName());
    }
    return fileNames;
  }
}
