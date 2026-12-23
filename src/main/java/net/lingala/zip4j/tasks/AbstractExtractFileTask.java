package net.lingala.zip4j.tasks;

import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.io.inputstream.ZipInputStream;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.LocalFileHeader;
import net.lingala.zip4j.model.UnzipParameters;
import net.lingala.zip4j.model.ZipModel;
import net.lingala.zip4j.progress.ProgressMonitor;
import net.lingala.zip4j.util.BitUtils;
import net.lingala.zip4j.util.UnzipUtil;
import net.lingala.zip4j.util.Zip4jUtil;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;

import static net.lingala.zip4j.util.InternalZipConstants.FILE_SEPARATOR;
import static net.lingala.zip4j.util.InternalZipConstants.MAX_ENTRY_PATH_DEPTH;

public abstract class AbstractExtractFileTask<T> extends AsyncZipTask<T> {

  private static final int MAX_SYMLINK_TARGET_LENGTH = 65536;

  private final ZipModel zipModel;
  private final UnzipParameters unzipParameters;
  // Reverse order, so that a directory comes after everything below it
  private final Map<File, FileHeader> extractedDirectories = new TreeMap<>(Collections.reverseOrder());

  public AbstractExtractFileTask(ZipModel zipModel, UnzipParameters unzipParameters,
                                 AsyncTaskParameters asyncTaskParameters) {
    super(asyncTaskParameters);
    this.zipModel = zipModel;
    this.unzipParameters = unzipParameters;
  }

  // Checked before anything is written. Declared sizes can be relied on, as ZipInputStream enforces them.
  protected void assertWithinExtractionLimits(List<FileHeader> fileHeaders) throws ZipException {
    if (fileHeaders.size() > unzipParameters.getMaxEntryCount()) {
      throw new ZipException("Number of entries to extract (" + fileHeaders.size() + ") exceeds the limit of "
          + unzipParameters.getMaxEntryCount());
    }

    long totalSize = 0;
    for (FileHeader fileHeader : fileHeaders) {
      long size = fileHeader.getUncompressedSize();
      if (size < 0 || size > unzipParameters.getMaxTotalUncompressedSize() - totalSize) {
        throw new ZipException("Total uncompressed size of the entries to extract exceeds the limit of "
            + unzipParameters.getMaxTotalUncompressedSize() + " bytes");
      }
      totalSize += size;

      if ((double) size / fileHeader.getCompressedSize() > unzipParameters.getMaxCompressionRatio()) {
        throw new ZipException("Compression ratio of entry " + fileHeader.getFileName() + " exceeds the limit of "
            + unzipParameters.getMaxCompressionRatio());
      }
    }
  }

  protected void extractFile(ZipInputStream zipInputStream, FileHeader fileHeader, String outputPath,
                             String newFileName, ProgressMonitor progressMonitor, byte[] readBuff) throws IOException {

    boolean isSymbolicLink = isSymbolicLink(fileHeader);
    if (isSymbolicLink && !unzipParameters.isExtractSymbolicLinks()) {
      return;
    }

    if (!outputPath.endsWith(FILE_SEPARATOR)) {
      outputPath += FILE_SEPARATOR;
    }

    assertEntryPathDepth(fileHeader);

    File outputFile = determineOutputFile(fileHeader, outputPath, newFileName);
    progressMonitor.setFileName(outputFile.getAbsolutePath());

    assertCanonicalPathsAreSame(outputFile, outputPath, fileHeader);

    verifyNextEntry(zipInputStream, fileHeader);

    if (fileHeader.isDirectory()) {
      if (!outputFile.exists()) {
        if (!outputFile.mkdirs()) {
          throw new ZipException("Could not create directory: " + outputFile);
        }
      }
      extractedDirectories.put(outputFile.getCanonicalFile(), fileHeader);
    } else if (isSymbolicLink) {
      createSymLink(zipInputStream, fileHeader, outputFile, progressMonitor, outputPath);
    } else {
      checkOutputDirectoryStructure(outputFile);
      if (Files.isSymbolicLink(outputFile.toPath())) {
        throw new ZipException("Cannot extract regular file to a path that is an existing symlink: "
            + fileHeader.getFileName());
      }
      unzipFile(zipInputStream, outputFile, progressMonitor, readBuff);
    }

    if (!isSymbolicLink && !fileHeader.isDirectory()) {
      UnzipUtil.applyFileAttributes(fileHeader, outputFile);
    }
  }

  // Has to be called after all entries are extracted. A read-only directory cannot be extracted into, and extracting
  // into a directory changes its last modified time.
  protected void applyDirectoryAttributes() {
    for (Map.Entry<File, FileHeader> entry : extractedDirectories.entrySet()) {
      // A later symlink entry can replace an empty directory. Do not change the target of that link.
      if (!Files.isSymbolicLink(entry.getKey().toPath())) {
        UnzipUtil.applyFileAttributes(entry.getValue(), entry.getKey());
      }
    }
  }

  private void assertCanonicalPathsAreSame(File outputFile, String outputPath, FileHeader fileHeader)
      throws IOException {

    String outputFileCanonicalPath = outputFile.getCanonicalPath();
    if (outputFile.isDirectory() && !outputFileCanonicalPath.endsWith(FILE_SEPARATOR)) {
      outputFileCanonicalPath = outputFileCanonicalPath + FILE_SEPARATOR;
    }

    String outputCanonicalPath = (new File(outputPath).getCanonicalPath());
    if (!outputCanonicalPath.endsWith(FILE_SEPARATOR)) {
      outputCanonicalPath += FILE_SEPARATOR;
    }

    // make sure no file is extracted outside the target directory (a.k.a. zip slip)
    if (!outputFileCanonicalPath.startsWith(outputCanonicalPath)) {
      throw new ZipException("illegal file name that breaks out of the target directory: "
          + fileHeader.getFileName());
    }
  }

  private void assertEntryPathDepth(FileHeader fileHeader) throws ZipException {
    String fileName = fileHeader.getFileName();
    if (fileName == null) {
      return;
    }

    int depth = 0;
    for (int i = 0; i < fileName.length(); i++) {
      char c = fileName.charAt(i);
      if (c == '/' || c == '\\') {
        depth++;
        if (depth > MAX_ENTRY_PATH_DEPTH) {
          throw new ZipException("Entry path depth " + depth + " exceeds maximum allowed depth of "
              + MAX_ENTRY_PATH_DEPTH + ": " + fileName.substring(0, Math.min(fileName.length(), 200)));
        }
      }
    }
  }

  private boolean isSymbolicLink(FileHeader fileHeader) {
    byte[] externalFileAttributes = fileHeader.getExternalFileAttributes();

    if (externalFileAttributes == null || externalFileAttributes.length < 4) {
      return false;
    }

    return BitUtils.isBitSet(externalFileAttributes[3], 5);
  }

  private void unzipFile(ZipInputStream inputStream, File outputFile, ProgressMonitor progressMonitor, byte[] buff)
      throws IOException {

    int readLength;
    try (OutputStream outputStream = new FileOutputStream(outputFile)) {
      while ((readLength = inputStream.read(buff)) != -1) {
        outputStream.write(buff, 0, readLength);
        progressMonitor.updateWorkCompleted(readLength);
        verifyIfTaskIsCancelled();
      }
    } catch (Exception e) {
      if (outputFile.exists()) {
        outputFile.delete();
      }
      throw  e;
    }
  }

  private void createSymLink(ZipInputStream zipInputStream, FileHeader fileHeader, File outputFile,
                             ProgressMonitor progressMonitor, String outputPath) throws IOException {

    String symLinkPath = new String(readCompleteEntry(zipInputStream, fileHeader, progressMonitor));

    if (!outputFile.getParentFile().exists() && !outputFile.getParentFile().mkdirs()) {
      throw new ZipException("Could not create parent directories");
    }

    Path linkTarget = Paths.get(symLinkPath);

    if (!unzipParameters.isAllowSymbolicLinksOutsideOutputDirectory()) {
      assertSymLinkTargetIsInsideOutputDirectory(linkTarget, outputFile, outputPath, fileHeader);
    }

    try {
      if (outputFile.exists()) {
        if (!outputFile.delete()) {
          throw new ZipException("Could not delete existing symlink " + outputFile);
        }
      }
      Files.createSymbolicLink(outputFile.toPath(), linkTarget);
    } catch (NoSuchMethodError error) {
      try (OutputStream outputStream = new FileOutputStream(outputFile)) {
        outputStream.write(symLinkPath.getBytes());
      }
    }
  }

  private void assertSymLinkTargetIsInsideOutputDirectory(Path linkTarget, File outputFile, String outputPath,
                                                          FileHeader fileHeader) throws IOException {
    if (linkTarget.getRoot() != null) {
      throw new ZipException("Symlink target is an absolute path outside the target directory: "
          + fileHeader.getFileName());
    }

    // A ".." after a name can climb out through another symlink, so only leading ".." segments are allowed
    boolean hasName = false;
    boolean hasParentReferenceAfterName = false;
    for (Path segment : linkTarget) {
      if ("..".equals(segment.toString())) {
        hasParentReferenceAfterName |= hasName;
      } else if (!".".equals(segment.toString())) {
        hasName = true;
      }
    }

    Path outputRoot = new File(outputPath).getCanonicalFile().toPath();
    Path resolvedTarget = outputFile.getParentFile().getCanonicalFile().toPath().resolve(linkTarget).normalize();
    if (hasParentReferenceAfterName || !resolvedTarget.startsWith(outputRoot)) {
      throw new ZipException("Symlink target breaks out of the target directory: "
          + fileHeader.getFileName());
    }
  }

  private byte[] readCompleteEntry(ZipInputStream zipInputStream, FileHeader fileHeader,
                                   ProgressMonitor progressMonitor) throws IOException {
    long uncompressedSize = fileHeader.getUncompressedSize();
    if (uncompressedSize <= 0 || uncompressedSize > MAX_SYMLINK_TARGET_LENGTH) {
      throw new ZipException("Invalid symlink target size: " + uncompressedSize);
    }
    byte[] b = new byte[(int) uncompressedSize];
    int readLength = zipInputStream.read(b);

    if (readLength != b.length) {
      throw new ZipException("Could not read complete entry");
    }

    // read until end of entry, so that crc or aes mac of the entry is verified
    if (zipInputStream.read(new byte[1]) != -1) {
      throw new ZipException("Entry has more data than its uncompressed size");
    }

    progressMonitor.updateWorkCompleted(b.length);
    return b;
  }

  private void verifyNextEntry(ZipInputStream zipInputStream, FileHeader fileHeader) throws IOException {
    if (BitUtils.isBitSet(fileHeader.getGeneralPurposeFlag()[0], 6)) {
      throw new ZipException("Entry with name " + fileHeader.getFileName() + " is encrypted with Strong Encryption. " +
          "Zip4j does not support Strong Encryption, as this is patented.");
    }

    LocalFileHeader localFileHeader = zipInputStream.getNextEntry(fileHeader, false);

    if (localFileHeader == null) {
      throw new ZipException("Could not read corresponding local file header for file header: "
          + fileHeader.getFileName());
    }

    if (!fileHeader.getFileName().equals(localFileHeader.getFileName())) {
      throw new ZipException("File header and local file header mismatch");
    }
  }

  private void checkOutputDirectoryStructure(File outputFile) throws ZipException {
    if (!outputFile.getParentFile().exists() && !outputFile.getParentFile().mkdirs()) {
      throw new ZipException("Unable to create parent directories: " + outputFile.getParentFile());
    }
  }

  private File determineOutputFile(FileHeader fileHeader, String outputPath, String newFileName) {
    String outputFileName = fileHeader.getFileName();
    if (Zip4jUtil.isStringNotNullAndNotEmpty(newFileName)) {
      outputFileName = newFileName;
    }
    return new File(outputPath, getFileNameWithSystemFileSeparators(outputFileName));
  }

  private String getFileNameWithSystemFileSeparators(String fileNameToReplace) {
    String formattedFileName = fileNameToReplace.replaceAll(":\\\\", "_");
    return formattedFileName.replaceAll("[/\\\\]", Matcher.quoteReplacement(FILE_SEPARATOR));
  }

  @Override
  protected ProgressMonitor.Task getTask() {
    return ProgressMonitor.Task.EXTRACT_ENTRY;
  }

  public ZipModel getZipModel() {
    return zipModel;
  }
}
