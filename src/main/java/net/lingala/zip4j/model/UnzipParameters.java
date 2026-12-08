package net.lingala.zip4j.model;

public class UnzipParameters {

  private boolean extractSymbolicLinks = true;
  private boolean allowSymbolicLinksOutsideOutputDirectory = false;
  private long maxEntryCount = Long.MAX_VALUE;
  private long maxTotalUncompressedSize = Long.MAX_VALUE;
  private double maxCompressionRatio = Double.POSITIVE_INFINITY;

  private boolean setFileAttributes = true;

  public boolean isExtractSymbolicLinks() {
    return extractSymbolicLinks;
  }

  public void setExtractSymbolicLinks(boolean extractSymbolicLinks) {
    this.extractSymbolicLinks = extractSymbolicLinks;
  }

  public boolean setFileAttributes() {
    return setFileAttributes;
  }

  public void setSetFileAttributes(boolean setFileAttributes) {
    this.setFileAttributes = setFileAttributes;
  public boolean isAllowSymbolicLinksOutsideOutputDirectory() {
    return allowSymbolicLinksOutsideOutputDirectory;
  }

  /**
   * Allows symbolic links with absolute targets, or targets outside the output directory.
   * Enable only for trusted archives.
   */
  public void setAllowSymbolicLinksOutsideOutputDirectory(boolean allowSymbolicLinksOutsideOutputDirectory) {
    this.allowSymbolicLinksOutsideOutputDirectory = allowSymbolicLinksOutsideOutputDirectory;
  }

  public long getMaxEntryCount() {
    return maxEntryCount;
  }

  /**
   * Limits the number of entries which one extract call may extract. Unlimited by default.
   */
  public void setMaxEntryCount(long maxEntryCount) {
    this.maxEntryCount = maxEntryCount;
  }

  public long getMaxTotalUncompressedSize() {
    return maxTotalUncompressedSize;
  }

  /**
   * Limits the total uncompressed size, in bytes, of the entries which one extract call may extract.
   * Unlimited by default.
   */
  public void setMaxTotalUncompressedSize(long maxTotalUncompressedSize) {
    this.maxTotalUncompressedSize = maxTotalUncompressedSize;
  }

  public double getMaxCompressionRatio() {
    return maxCompressionRatio;
  }

  /**
   * Limits the ratio of uncompressed to compressed size of each extracted entry. Unlimited by default.
   * Small files with repetitive content can have high ratios, so do not set this too low.
   */
  public void setMaxCompressionRatio(double maxCompressionRatio) {
    this.maxCompressionRatio = maxCompressionRatio;
  }
}
