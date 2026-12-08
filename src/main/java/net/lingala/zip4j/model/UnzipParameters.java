package net.lingala.zip4j.model;

public class UnzipParameters {

  private boolean extractSymbolicLinks = true;
  private boolean allowSymbolicLinksOutsideOutputDirectory = false;

  public boolean isExtractSymbolicLinks() {
    return extractSymbolicLinks;
  }

  public void setExtractSymbolicLinks(boolean extractSymbolicLinks) {
    this.extractSymbolicLinks = extractSymbolicLinks;
  }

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
}
