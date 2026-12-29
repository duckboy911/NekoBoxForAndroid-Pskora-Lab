package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.proto.TUN_NET_CLIENT_VERSION
import io.nekohasekai.sagernet.bg.proto.UrlTest
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.fmt.buildConfig
import io.nekohasekai.sagernet.fmt.v2ray.VMessBean
import io.nekohasekai.sagernet.fmt.v2ray.tunNetSelection
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.app
import io.nekohasekai.sagernet.ktx.onMainDispatcher
import io.nekohasekai.sagernet.plugin.PluginManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import libcore.Libcore
import java.io.File
import java.util.UUID

internal fun ProxyEntity.testTunNetSelection() = runCatching {
    buildConfig(this, forTest = true).trafficMap.values.flatten()
        .mapNotNull { (it.requireBean() as? VMessBean)?.tunNetSelection() }
        .distinct()
        .singleOrNull()
}.getOrNull()

internal fun prepareTestTunNetBatch(): String = Libcore.prepareTunNetBatch(
    "https://client-api.nexttun.net/api/v1/client",
    app.noBackupFilesDir.absolutePath,
    TUN_NET_CLIENT_VERSION,
)

internal val nodeDelayOrder = compareBy<ProxyEntity> { if (it.status == 1) it.ping else Int.MAX_VALUE }
    .thenBy { it.userOrder }

internal data class NodeMeasurement(val status: Int, val ping: Int = 0, val error: String? = null) {
    fun applyTo(profile: ProxyEntity) {
        profile.status = status
        profile.ping = ping
        profile.error = error
    }
}

internal data class NodeChange(
    val groupId: Long,
    val id: Long? = null,
    val measurement: NodeMeasurement? = null,
) {
    fun applyTo(profiles: Map<Long, ProxyEntity>) {
        val value = measurement ?: return
        if (id == null) {
            for (profile in profiles.values) if (profile.groupId == groupId) value.applyTo(profile)
        } else {
            val profile = profiles[id] ?: return
            if (profile.groupId == groupId) value.applyTo(profile)
        }
    }
}

internal object NodeLatency {
    private data class Single(val groupId: Long, val job: Job)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val singles = mutableMapOf<Long, Single>()
    private val clearing = mutableSetOf<Long>()
    private var batch: Batch? = null
    private var capacity = 1
    private var slots = Semaphore(capacity)
    val listeners = mutableSetOf<(NodeChange) -> Unit>()

    private fun notify(change: NodeChange) = listeners.forEach { it(change) }

    fun running(id: Long) = id in singles
    fun hasBatch(groupId: Long) = batch?.groupId == groupId
    fun blocked(groupId: Long, id: Long) = groupId in clearing ||
            (hasBatch(groupId) && batch?.ids?.contains(id) != false)

    private fun configureSlots() {
        if (batch != null || singles.isNotEmpty() || slots.availablePermits != capacity) return
        val limit = DataStore.connectionTestConcurrent.coerceAtLeast(1)
        if (limit != capacity) {
            capacity = limit
            slots = Semaphore(limit)
        }
    }

    private suspend fun measure(profile: ProxyEntity): Int {
        val test = UrlTest()
        val selection = profile.testTunNetSelection()
        currentCoroutineContext().ensureActive()
        if (selection == null) return test.doTest(profile)
        val directory = File(app.noBackupFilesDir, "tunnet/tests/${UUID.randomUUID()}")
        val batch = prepareTestTunNetBatch()
        try {
            currentCoroutineContext().ensureActive()
            return test.doTest(profile, batch, File(directory, "snapshot.json").absolutePath)
        } finally {
            runCatching { Libcore.releaseTunNetBatch(batch) }
            directory.deleteRecursively()
        }
    }

    fun test(groupId: Long, id: Long) {
        if (running(id) || blocked(groupId, id)) return
        configureSlots()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            var result: NodeMeasurement? = null
            try {
                result = withContext(Dispatchers.IO) {
                    slots.withPermit {
                        val profile = SagerDatabase.proxyDao.getById(id) ?: return@withPermit null
                        if (profile.groupId != groupId) return@withPermit null
                        val measurement = try {
                            NodeMeasurement(1, measure(profile))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val failure = dashboardConnectionTestFailure(e)
                            if (failure is DashboardConnectionTestResult.Failure) {
                                val status = if (e is PluginManager.PluginNotFoundException) 2 else 3
                                NodeMeasurement(status, error = failure.reason)
                            } else {
                                NodeMeasurement(2, error = app.getString(R.string.connection_test_timeout_error))
                            }
                        }
                        persist(profile, measurement)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logs.w(e)
            } finally {
                if (singles[id]?.job === coroutineContext.job) {
                    singles.remove(id)
                    notify(NodeChange(groupId, id, result))
                }
            }
        }
        singles[id] = Single(groupId, job)
        notify(NodeChange(groupId, id))
        job.start()
    }

    fun cancel(id: Long) {
        val single = singles.remove(id) ?: return
        single.job.cancel()
        notify(NodeChange(single.groupId, id))
    }

    fun clear(groupId: Long) {
        if (!clearing.add(groupId)) return
        batch?.takeIf { it.groupId == groupId }?.job?.cancel()
        singles.filterValues { it.groupId == groupId }.keys.forEach(::cancel)
        notify(NodeChange(groupId))
        scope.launch {
            var result: NodeMeasurement? = null
            try {
                withContext(Dispatchers.IO) {
                    SagerDatabase.instance.runInTransaction {
                        SagerDatabase.instance.openHelper.writableDatabase.execSQL(
                            "UPDATE proxy_entities SET status = 0, ping = 0, error = NULL WHERE groupId = ?",
                            arrayOf(groupId),
                        )
                    }
                }
                result = NodeMeasurement(0)
            } catch (e: Exception) {
                Logs.w(e)
            } finally {
                clearing.remove(groupId)
                notify(NodeChange(groupId, measurement = result))
            }
        }
    }

    fun beginBatch(groupId: Long): Batch? {
        if (DataStore.runningTest || groupId in clearing) return null
        configureSlots()
        DataStore.runningTest = true
        val next = Batch(groupId, capacity, slots)
        batch = next
        notify(NodeChange(groupId))
        return next
    }

    class Batch(val groupId: Long, val concurrency: Int, val slots: Semaphore) {
        lateinit var job: Job
        var ids: Set<Long>? = null
            private set

        suspend fun include(profiles: List<ProxyEntity>) {
            val selected = profiles.mapTo(hashSetOf()) { it.id }
            onMainDispatcher {
                ids = selected
                singles.keys.filter { it in selected }.forEach(::cancel)
                notify(NodeChange(groupId))
            }
        }

        suspend fun record(profile: ProxyEntity) {
            val result = NodeMeasurement(profile.status, profile.ping, profile.error)
            if (persist(profile, result) != null) {
                onMainDispatcher { notify(NodeChange(groupId, profile.id, result)) }
            }
        }

        fun finish() {
            if (batch !== this) return
            batch = null
            DataStore.runningTest = false
            notify(NodeChange(groupId))
        }
    }

    private suspend fun persist(profile: ProxyEntity, value: NodeMeasurement): NodeMeasurement? {
        val job = currentCoroutineContext().job
        var saved = false
        SagerDatabase.instance.runInTransaction {
            // Native URL tests can return after cancellation; recheck inside the same writer lock as clear.
            job.ensureActive()
            val current = SagerDatabase.proxyDao.getById(profile.id) ?: return@runInTransaction
            if (current.groupId != profile.groupId || current.uuid != profile.uuid ||
                current.type != profile.type || current.requireBean() != profile.requireBean()
            ) return@runInTransaction
            SagerDatabase.instance.openHelper.writableDatabase.execSQL(
                "UPDATE proxy_entities SET status = ?, ping = ?, error = ? WHERE id = ? AND groupId = ?",
                arrayOf(value.status, value.ping, value.error, current.id, current.groupId),
            )
            saved = true
        }
        return value.takeIf { saved }
    }
}
