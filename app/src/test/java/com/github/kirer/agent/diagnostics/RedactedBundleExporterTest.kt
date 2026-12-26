package com.github.kirer.agent.diagnostics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RedactedBundleExporterTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun blockedDirectoryReturnsFailure() = runBlocking {
        val blocker = temp.newFile("exports")
        val result = RedactedBundleExporter.writeBundle({ temp.root }) { "{}" }
        assertTrue(blocker.isFile)
        assertTrue((result as ExportResult.Failure).reason.contains("目录"))
    }

    @Test fun failedRenameCleansTemporaryFile() = runBlocking {
        val target = temp.newFolder("exports", "agent-diagnostics-latest.json")
        val result = RedactedBundleExporter.writeBundle({ temp.root }) { "{}" }
        assertTrue((result as ExportResult.Failure).reason.contains("写入"))
        assertEquals(listOf(target), target.parentFile!!.listFiles()!!.toList())
    }

    @Test fun replacesPreviousExportOffCallerThread() = runBlocking {
        val caller = Thread.currentThread()
        val dir = temp.newFolder("exports")
        val target = File(dir, "agent-diagnostics-latest.json")
        target.writeText("old")
        val content = """{"status":"成功"}"""
        val result = RedactedBundleExporter.writeBundle({
            assertNotSame(caller, Thread.currentThread())
            temp.root
        }) { content }
        assertEquals(ExportResult.Success(target.name, content.toByteArray().size.toLong()), result)
        assertEquals(content, target.readText())
        assertEquals(listOf(target), dir.listFiles()!!.toList())
    }

    @Test(expected = CancellationException::class)
    fun cancellationPropagates() {
        runBlocking {
            RedactedBundleExporter.writeBundle({ temp.root }) { throw CancellationException() }
        }
    }
}
