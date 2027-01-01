package com.aicloset.app

import androidx.work.WorkInfo
import com.aicloset.app.data.worker.BatchImportWorker
import com.aicloset.app.ui.closet.ImportWorkSnapshot
import com.aicloset.app.ui.closet.ImportWorkStateResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID

class V212BackgroundImportTest {

    @Test
    fun manifestRoundTrip_preservesPathsAndPerItemCheckpoint() {
        val tempDir = Files.createTempDirectory("ai_closet_manifest_test").toFile()
        try {
            val manifest = File(tempDir, "manifest_test.txt")
            val paths = listOf(
                "/data/user/0/com.aicloset.app/files/import_queue/staged_1.jpg",
                "/data/user/0/com.aicloset.app/files/import_queue/staged_2.png",
                "/data/user/0/com.aicloset.app/files/import_queue/staged_3.webp"
            )
            BatchImportWorker.writeManifestPaths(manifest, paths)
            assertEquals(paths, BatchImportWorker.readManifestPaths(manifest))

            // Simulate checkpoint after item 0 completes
            val remaining = paths.drop(1)
            BatchImportWorker.writeManifestPaths(manifest, remaining)
            assertEquals(remaining, BatchImportWorker.readManifestPaths(manifest))

            // Simulate empty checkpoint cleanup
            BatchImportWorker.writeManifestPaths(manifest, emptyList())
            assertTrue(BatchImportWorker.readManifestPaths(manifest).isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun selectActiveWork_prioritizesRunningThenEnqueuedThenBlocked() {
        val blocked = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.BLOCKED)
        val enqueued = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.ENQUEUED)
        val running = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.RUNNING)
        val done = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.SUCCEEDED)

        assertEquals(running, ImportWorkStateResolver.selectActiveWork(listOf(done, blocked, enqueued, running)))
        assertEquals(enqueued, ImportWorkStateResolver.selectActiveWork(listOf(done, blocked, enqueued)))
        assertEquals(blocked, ImportWorkStateResolver.selectActiveWork(listOf(done, blocked)))
        assertNull(ImportWorkStateResolver.selectActiveWork(listOf(done)))
    }

    @Test
    fun selectLatestFinishedWork_picksNewestWorkInsteadOfStaleFirstWork() {
        val oldSucceeded = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.SUCCEEDED)
        val newFailed = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.FAILED)

        val pickedWithoutExpected = ImportWorkStateResolver.selectLatestFinishedWork(
            infos = listOf(oldSucceeded, newFailed),
            expectedWorkId = null,
            lastHandledId = oldSucceeded.id
        )
        assertEquals(newFailed, pickedWithoutExpected)

        val pickedWithExpected = ImportWorkStateResolver.selectLatestFinishedWork(
            infos = listOf(newFailed, oldSucceeded),
            expectedWorkId = newFailed.id,
            lastHandledId = oldSucceeded.id
        )
        assertEquals(newFailed, pickedWithExpected)
    }

    @Test
    fun selectLatestFinishedWork_returnsNullWhenAlreadyHandled() {
        val oldSucceeded = ImportWorkSnapshot(UUID.randomUUID(), WorkInfo.State.SUCCEEDED)
        val result = ImportWorkStateResolver.selectLatestFinishedWork(
            infos = listOf(oldSucceeded),
            expectedWorkId = oldSucceeded.id,
            lastHandledId = oldSucceeded.id
        )
        assertNull(result)
    }
}
