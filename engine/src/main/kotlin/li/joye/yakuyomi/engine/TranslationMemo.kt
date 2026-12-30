package li.joye.yakuyomi.engine

/** Optional app-owned memo for complete, context-preserving LLM responses. The key is a digest, not a credential. */
interface TranslationMemo {
    suspend fun get(key: String): List<String>?
    suspend fun put(key: String, translations: List<String>)
}
