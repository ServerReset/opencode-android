package ai.opencode.core.sharing

import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch

/**
 * Port of swift-sharing's `SharedKey`: an identity, a default, a serializer and where the value
 * lives.
 */
class SharedKey<T>(
    val id: String,
    val default: T,
    val serializer: KSerializer<T>,
    val storage: SharedStorageKind,
) {
    override fun toString(): String = "SharedKey($storage:$id)"

    companion object {
        /** Non-secret preferences only. */
        inline fun <reified T> appStorage(name: String, default: T) =
            SharedKey(name, default, kotlinx.serialization.serializer<T>(), SharedStorageKind.AppStorage)

        /** `.fileStorage(dir/name)` → a JSON file under the matching Android directory. */
        inline fun <reified T> fileStorage(directory: FileDirectory, fileName: String, default: T) =
            SharedKey(fileName, default, kotlinx.serialization.serializer<T>(), SharedStorageKind.File(directory))

        /** An Android Keystore-encrypted, no-backup file, for anything carrying a secret. */
        inline fun <reified T> keychain(name: String, default: T) =
            SharedKey(name, default, kotlinx.serialization.serializer<T>(), SharedStorageKind.Keychain)

        /** Process-lifetime only. */
        inline fun <reified T> inMemory(name: String, default: T) =
            SharedKey(name, default, kotlinx.serialization.serializer<T>(), SharedStorageKind.InMemory)
    }
}

sealed interface SharedStorageKind {
    data object AppStorage : SharedStorageKind
    data class File(val directory: FileDirectory) : SharedStorageKind
    data object Keychain : SharedStorageKind
    data object InMemory : SharedStorageKind
}

enum class FileDirectory {
    /** `filesDir/documents`. */
    Documents,
    /** `cacheDir`. */
    Caches,
    /** `filesDir/support`. */
    ApplicationSupport,
}

/**
 * Port of `@Shared(.key) var value`. Writes persist in the background; [set] and [update] skip
 * unchanged values. Equality is by key identity, so assert shared values directly in tests.
 */
class Shared<T> internal constructor(
    val key: SharedKey<T>,
    private val reference: SharedReference<T>,
) {
    val value: T get() = reference.state.value
    val flow: StateFlow<T> get() = reference.state.asStateFlow()

    /** Writes [newValue] if it differs. */
    fun set(newValue: T) = reference.update { newValue }

    /** An atomic read-modify-write; unchanged results are not saved. */
    fun update(transform: (T) -> T) = reference.update(transform)

    override fun equals(other: Any?): Boolean = other is Shared<*> && other.reference === reference
    override fun hashCode(): Int = System.identityHashCode(reference)
    override fun toString(): String = "Shared(${key.id}=$value)"
}

/** Resolves `@Shared(key)` against the current [SharedStore] dependency. */
fun <T> shared(key: SharedKey<T>): Shared<T> = dependency(SharedStore).reference(key)

/** One live value per (store, key): every `shared(key)` in a process sees the same reference. */
internal class SharedReference<T>(
    private val key: SharedKey<T>,
    private val bytes: SharedBytes,
    private val json: Json,
) {
    val state: MutableStateFlow<T> = MutableStateFlow(load())
    private val lock = Any()

    private fun load(): T {
        val data = bytes.read(key.storage, key.id) ?: return key.default
        return runCatching { json.decodeFromString(key.serializer, data.decodeToString()) }.getOrElse { key.default }
    }

    fun update(transform: (T) -> T) = synchronized(lock) {
        val old = state.value
        val new = transform(old)
        if (new == old) return
        state.value = new
        // Inside the lock so writes keep transition order. Live storage encodes file keys on its
        // writer thread and skips in-memory keys.
        bytes.writeEncoded(key.storage, key.id) { json.encodeToString(key.serializer, new).encodeToByteArray() }
    }

    /** Drops the saved value and goes back to the default ([SharedStore.remove]). */
    fun remove() = synchronized(lock) {
        state.value = key.default
        bytes.write(key.storage, key.id, null)
    }
}

/** Where shared values persist. Tests get a fresh in-memory store per test container. */
class SharedStore internal constructor(private val bytes: SharedBytes) {
    private val references = ConcurrentHashMap<Pair<SharedStorageKind, String>, SharedReference<*>>()

    /** One first read per key; other callers wait for that key only, not for every key. */
    private val loading = ConcurrentHashMap<Pair<SharedStorageKind, String>, CountDownLatch>()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> reference(key: SharedKey<T>): Shared<T> {
        val id = key.storage to key.id
        references[id]?.let { return Shared(key, it as SharedReference<T>) }
        val latch = CountDownLatch(1)
        val inFlight = loading.putIfAbsent(id, latch)
        if (inFlight == null) {
            try {
                val created = SharedReference(key, bytes, json)
                references[id] = created
                return Shared(key, created)
            } finally {
                loading.remove(id)
                latch.countDown()
            }
        }
        inFlight.await()
        val loaded = references[id] ?: SharedReference(key, bytes, json).also { references[id] = it }
        return Shared(key, loaded as SharedReference<T>)
    }

    /** Waits for every pending write (backgrounding, tests). */
    fun flush() = bytes.flush()

    /**
     * Whether [key] has a saved value, not just its default. For one-time migrations of keys
     * earlier builds wrote.
     */
    fun contains(key: SharedKey<*>): Boolean = bytes.read(key.storage, key.id) != null

    /**
     * Removes [key]'s saved value; a reference already open falls back to the key's default. For
     * one-time migrations of retired keys.
     */
    fun remove(key: SharedKey<*>) {
        val ref = references[key.storage to key.id]
        if (ref != null) ref.remove() else bytes.write(key.storage, key.id, null)
    }

    companion object Key : DependencyKey<SharedStore> {
        override val liveValue: SharedStore by lazy { SharedStore(LiveSharedBytes.create()) }
        override val testValue: SharedStore get() = inMemory()

        fun inMemory(): SharedStore = SharedStore(InMemorySharedBytes())
    }
}

/** Byte-level persistence behind [SharedStore]. */
internal interface SharedBytes {
    fun read(kind: SharedStorageKind, id: String): ByteArray?
    fun write(kind: SharedStorageKind, id: String, data: ByteArray?)

    /**
     * [write] with the bytes made by [encode]. Live storage runs [encode] on its writer thread for
     * file keys and skips in-memory keys entirely.
     */
    fun writeEncoded(kind: SharedStorageKind, id: String, encode: () -> ByteArray) = write(kind, id, encode())
    fun flush() {}
}

internal class InMemorySharedBytes : SharedBytes {
    private val values = HashMap<Pair<SharedStorageKind, String>, ByteArray>()
    override fun read(kind: SharedStorageKind, id: String): ByteArray? = synchronized(values) { values[kind to id] }
    override fun write(kind: SharedStorageKind, id: String, data: ByteArray?) {
        synchronized(values) { if (data == null) values.remove(kind to id) else values[kind to id] = data }
    }
}
