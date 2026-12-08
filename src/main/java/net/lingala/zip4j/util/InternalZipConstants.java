/*
 * Copyright 2010 Srikanth Reddy Lingala
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.lingala.zip4j.util;

import java.io.File;
import java.nio.charset.Charset;

public final class InternalZipConstants {

  private InternalZipConstants() {

  }

  public static final int ENDHDR = 22;	// END header size
  public static final int STD_DEC_HDR_SIZE = 12;
  public static final int MAX_COMMENT_SIZE = 65536;
  public static final int MAX_FILE_NAME_LENGTH = 4096;
  public static final long MAX_TOTAL_CD_STRING_BYTES = 128L * 1024 * 1024;

  //AES Constants
  public static final int AES_AUTH_LENGTH = 10;
  public static final int AES_BLOCK_SIZE = 16;
  public static final int AES_EXTRA_DATA_RECORD_SIZE = 11;
  public static final String AES_MAC_ALGORITHM = "HmacSHA1";
  public static final String AES_HASH_CHARSET = "ISO-8859-1";
  public static final int AES_HASH_ITERATIONS = 1000;
  public static final int AES_PASSWORD_VERIFIER_LENGTH = 2;

  public static final int MIN_SPLIT_LENGTH = 65536;
  public static final long ZIP_64_SIZE_LIMIT = 4294967295L;
  public static final int ZIP_64_NUMBER_OF_ENTRIES_LIMIT = 65535;

  public static final int BUFF_SIZE = 1024 * 4;
  public static final int MIN_BUFF_SIZE = 512;

  // Update local file header constants
  // This value holds the number of bytes to skip from
  // the offset of start of local header
  public static final int UPDATE_LFH_CRC = 14;

  public static final int UPDATE_LFH_COMP_SIZE = 18;

  public static final int UPDATE_LFH_UNCOMP_SIZE = 22;

  public static final String FILE_SEPARATOR = File.separator;

  public static final String ZIP_FILE_SEPARATOR = "/";

  public static final int MAX_ALLOWED_ZIP_COMMENT_LENGTH = 0xFFFF;

  public static final String ZIP_STANDARD_CHARSET_NAME = "Cp437";

  // StandardCharset.UTF-8 could have been used below but StandardCharset does not exist in older versions of Android
  public static final Charset CHARSET_UTF_8 = Charset.forName("UTF-8");

  public static final Charset ZIP4J_DEFAULT_CHARSET = CHARSET_UTF_8;

  // Limits for extra data records to prevent heap amplification attacks (CWE-770).
  // Each on-disk extra data record (min 4-5 bytes) inflates to ~60 bytes of retained heap.
  public static final int MAX_EXTRA_DATA_RECORDS_PER_ENTRY = 256;

  // Cumulative byte budget for extra field data across all central directory entries.
  // Fail-fast: exceeding this throws ZipException rather than silently dropping records.
  // Override at runtime with -Dzip4j.maxTotalExtraFieldSize=<bytes>.
  public static final long DEFAULT_MAX_TOTAL_EXTRA_FIELD_SIZE = 8L * 1024 * 1024;

  // Minimum size of a central directory entry: 46 bytes fixed header + 1 byte filename
  public static final int MIN_CENTRAL_DIRECTORY_ENTRY_SIZE = 47;
  public static final int MIN_LOCAL_FILE_HEADER_SIZE = 30;

  public static final String SEVEN_ZIP_SPLIT_FILE_EXTENSION_PATTERN = ".zip.001";

  public static final boolean USE_UTF8_FOR_PASSWORD_ENCODING_DECODING = true;

  /**
   * Maximum number of path components (directory depth) allowed in a zip entry name.
   * Limits the cost of File.getCanonicalPath() and File.mkdirs() on deeply nested paths.
   */
  public static final int MAX_ENTRY_PATH_DEPTH = 256;
}
