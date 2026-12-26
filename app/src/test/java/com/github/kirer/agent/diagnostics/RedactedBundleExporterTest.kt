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

    @Test fun redactionNoticeDisclosesMetadataAndExclusions() {
        val notice = RedactedBundleExporter.REDACTION_NOTICE
        val disclosures = listOf(
            "精确导出时间", "应用名", "包名", "应用版本", "设备厂商", "型号", "Android 版本", "API 级别",
            "计数", "任务状态", "能力状态", "虚拟屏策略", "不含消息正文、回复文本、token 或凭据",
        )
        disclosures.forEach { assertTrue("缺少披露项 $it", notice.contains(it)) }
    }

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
