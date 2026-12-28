package com.bubblereader.data.model

/** Result of checking a comic against local ComicInfo.xml and open sources (Wikipedia, OpenLibrary). */
enum class MetadataStatus {
    /** Not checked yet. */
    LOCAL,

    /** Story arc confirmed by an open source (or ComicInfo + open source). */
    VERIFIED,

    /** Series / chronology confirmed, but no named story arc could be verified. */
    PARTIAL,

    /** Open sources were reachable, but no matching series/arc was found. */
    NOT_FOUND,

    /** Open sources could not be reached; local data is still organized. */
    ERROR,
}
