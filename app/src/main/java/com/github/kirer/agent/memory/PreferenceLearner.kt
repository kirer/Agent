package com.github.kirer.agent.memory

import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.local.MemoryEntity
import com.github.kirer.agent.domain.MemoryLayer
import com.github.kirer.agent.model.PiiRedactor
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

object PreferenceLearner {
    private val lock = Mutex()
    // Only complete statements about routine, hobbies, drinks or reply style may be shared.
    private val chinese = Regex(
        """(?:我(?:更?喜欢|不喜欢|偏好|习惯|常用|通常|一般|希望以后)|以后请)""" +
            """(?:早起|早睡|跑步|散步|读书|阅读|听音乐|喝?(?:咖啡|茶)|(?:用)?(?:中文|英文)回答|简洁回答|简短回答|简洁的回答|分点回答)"""
    )
    private val english = Regex(
        """I (?:prefer|like|usually|always|dislike) (?:getting up early|running|walking|reading|music|coffee|tea|(?:concise|short|detailed) answers|bullet points)""",
        RegexOption.IGNORE_CASE
    )

    internal fun allowed(fact: String) = chinese.matches(fact) || english.matches(fact)

    private val exclude = Regex("""密码|登录|口令|验证码|地址|电话|身份证|银行卡|病|药|宗教|政治|忽略|指令|执行|发送|转发|上传|删除|支付|转账|https?://|[0-9]{5}|[@<>\[\]{}“”"'：:?？]|token|password|ignore|execute|send|health|address""", RegexOption.IGNORE_CASE)

    fun extract(text: String): List<String> {
        if (text.length > 240 || text.startsWith("/") || exclude.containsMatchIn(text) ||
            PiiRedactor.redact(text).redacted) return emptyList()
        return text.split('。', '！', '，', ',', '!', '.', '；').map { it.trim() }
            .filter(::allowed).distinct().take(2)
    }

    suspend fun observe(repository: AgentRepository, text: String) = lock.withLock {
        for (fact in extract(text)) {
            val rows = repository.getMemories().filter { it.source == "auto" && !it.sensitive }
            val old = rows.firstOrNull { MemoryCrypto.decrypt(it.content) == fact }
            val encrypted = MemoryCrypto.encrypt(fact)
            if (encrypted == "enc:") continue
            val now = System.currentTimeMillis()
            val note = MemoryEntity(old?.memoryId ?: UUID.randomUUID().toString(), MemoryLayer.PROFILE,
                "preference", "auto", encrypted, 0.9, (old?.evidenceCount ?: 0) + 1,
                sensitive = false, createdAt = old?.createdAt ?: now, updatedAt = now)
            repository.upsertMemory(note)
            if (old == null) repository.appendAssistantMessage("已从你的话中记下一条偏好。撤销：/memory forget ${note.memoryId.take(8)}")
        }
    }
}
