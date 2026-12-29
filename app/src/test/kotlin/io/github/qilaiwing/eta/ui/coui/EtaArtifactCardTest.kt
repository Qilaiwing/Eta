package io.github.qilaiwing.eta.ui.coui

import org.junit.Assert.assertEquals
import org.junit.Test

class EtaArtifactCardTest {

    @Test
    fun fileKindByExtension() {
        assertEquals(EtaArtifactKind.Document, artifactKindForFileName("报告.PDF"))
        assertEquals(EtaArtifactKind.Code, artifactKindForFileName("Main.kt"))
        assertEquals(EtaArtifactKind.ImageFile, artifactKindForFileName("cover.webp"))
        assertEquals(EtaArtifactKind.Audio, artifactKindForFileName("song.flac"))
        assertEquals(EtaArtifactKind.Video, artifactKindForFileName("clip.mp4"))
        assertEquals(EtaArtifactKind.Archive, artifactKindForFileName("backup.zip"))
        assertEquals(EtaArtifactKind.GenericFile, artifactKindForFileName("data.bin"))
        assertEquals(EtaArtifactKind.GenericFile, artifactKindForFileName("LICENSE"))
        assertEquals(
            EtaArtifactKind.Folder,
            artifactKindForFileName("photos", isDirectory = true),
        )
    }

    @Test
    fun formatArtifactSizeUnits() {
        assertEquals("0 B", formatArtifactSize(0L))
        assertEquals("512 B", formatArtifactSize(512L))
        assertEquals("1.0 KB", formatArtifactSize(1024L))
        assertEquals("1.5 MB", formatArtifactSize(1536L * 1024L))
        assertEquals("2.0 GB", formatArtifactSize(2L * 1024L * 1024L * 1024L))
        assertEquals("1.0 TB", formatArtifactSize(1024L * 1024L * 1024L * 1024L))
    }
}
