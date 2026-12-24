package com.lagradost.cloudstream3.ui.settings.testing

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.utils.TestingUtils.ProviderTestOptions
import com.lagradost.cloudstream3.utils.TestingUtils.TestResultProvider
import com.lagradost.cloudstream3.utils.TestingUtils.runSingleProviderTest
import com.lagradost.cloudstream3.utils.accountAppSettings
import com.lagradost.cloudstream4.state.ActionHandler
import com.lagradost.cloudstream4.state.DefaultStateContainer
import com.lagradost.cloudstream4.state.DerivedState
import com.lagradost.cloudstream4.state.FilterByQuery
import com.lagradost.cloudstream4.state.Log
import com.lagradost.cloudstream4.state.LogItem
import com.lagradost.cloudstream4.state.LogLevel
import com.lagradost.cloudstream4.state.MultiActiveQuery
import com.lagradost.cloudstream4.state.SearchableDataState
import com.lagradost.cloudstream4.state.SortByName
import com.lagradost.cloudstream4.state.StateContainer
import com.lagradost.cloudstream4.state.UniqueItem
import com.lagradost.cloudstream4.state.edit
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

@Immutable
data class ImmutableTestResult(
    val name: String,
    val language: String,
    val plugin: String?,
    override val uuid: Uuid,
    /** File path of the plugin this provider comes from, null for built-in providers */
    val sourcePlugin: String? = null,
    val log: PersistentList<LogItem> = persistentListOf(),
    val highestLogLevel: LogLevel = LogLevel.Verbose,
    val isLoading: Boolean = false,
    val result: TestResultProvider? = null,
) : UniqueItem {
    /** Chip category: untested, or the worst log level of the finished test. */
    val status: ProviderTestStatus
        get() = when {
            result == null -> ProviderTestStatus.NoData
            highestLogLevel == LogLevel.Error || highestLogLevel == LogLevel.Fatal ->
                ProviderTestStatus.Failed
            highestLogLevel == LogLevel.Warning -> ProviderTestStatus.Warning
            else -> ProviderTestStatus.Passed
        }

    fun addMessage(message: LogItem): ImmutableTestResult {
        val lastMessage = log.lastOrNull()

        /** If we have a very similar message at almost the same time,
         * then append it instead of adding a new message*/
        if (lastMessage != null
            && lastMessage.level == message.level
            && lastMessage.tag == message.tag
            && (message.date - lastMessage.date) < 100.milliseconds
        ) {
            return copy(
                log = log.replacingAt(log.lastIndex, lastMessage.copy(
                    message = lastMessage.message + "\n" + message.message,
                    date = message.date
                ))
            )
        }

        return copy(log = log.adding(message))
    }
}

/** The four Provider test status chips, derived from the test result. */
enum class ProviderTestStatus {
    NoData, Passed, Warning, Failed
}

@Immutable
data class FilterTestResults(
    val searchFilter: FilterByQuery<ImmutableTestResult> = FilterByQuery(query = "") { it.name },
    /** Selected status chips; empty means no status filtering (show all). */
    val statusFilter: PersistentSet<ProviderTestStatus> = persistentSetOf(),
) : Function1<ImmutableTestResult, Boolean> {
    override fun invoke(result: ImmutableTestResult): Boolean =
        // A provider that is currently being tested stays visible so its row
        // does not vanish mid-test when a status filter is active.
        (result.isLoading || statusFilter.isEmpty() || statusFilter.contains(result.status)) &&
            searchFilter(result)

    fun setQuery(newQuery: String): FilterTestResults {
        return copy(searchFilter = searchFilter.update(newQuery))
    }

    fun setStatus(newStatus: PersistentSet<ProviderTestStatus>): FilterTestResults {
        return copy(statusFilter = newStatus)
    }
}

@Immutable
data class DerivedTestState(
    val statusCount: PersistentMap<ProviderTestStatus, Int> = zero
) : DerivedState<DerivedTestState, ImmutableTestResult> {
    companion object {
        val zero = ProviderTestStatus.entries.associateWith { 0 }.toPersistentMap()
    }

    override fun clearing(): DerivedTestState = DerivedTestState()
    override fun adding(value: ImmutableTestResult): DerivedTestState =
        copy(statusCount = statusCount.edit(value.status) { plus(1) })

    override fun removing(value: ImmutableTestResult): DerivedTestState =
        copy(statusCount = statusCount.edit(value.status) { minus(1) })
}


/**
 * To avoid issues with the uniqueness of a MainAPI, we use an Uuid to refer to each MainAPI
 * */
@Immutable
data class TestState(
    val sorting: SortByName<ImmutableTestResult> = SortByName { it.name },
    val filtering: FilterTestResults = FilterTestResults(),
    val items: SearchableDataState<Uuid, ImmutableTestResult, DerivedTestState> = SearchableDataState.from(
        state = DerivedTestState(),
        data = persistentMapOf(),
        sortedBy = sorting,
        filteredBy = filtering
    ),
    val activeQueries: Int = 0,
    val internalApis: PersistentMap<Uuid, MainAPI> = persistentMapOf(),
    /** How many extensions the last delete action removed, null when no feedback is pending */
    val deleteFeedback: Int? = null,
    /** Which checks the test runs (ticked by the user, persisted per account) */
    val checkHomepage: Boolean = true,
    val checkSearch: Boolean = true,
    val checkPlayback: Boolean = true,
) {
    val total: Int = internalApis.size
}


@Immutable
sealed class TestAction {
    object Start : TestAction()
    object Cancel : TestAction()
    object DeleteFailed : TestAction()
    object ClearDeleteFeedback : TestAction()
    data class Init(val apis: List<MainAPI>) : TestAction()
    data class StartSingle(val uuid: Uuid) : TestAction()
    data class ClearSingle(val uuid: Uuid) : TestAction()
    data class CancelSingle(val uuid: Uuid) : TestAction()
    data class DeleteSingle(val uuid: Uuid) : TestAction()
    data class Search(val query: String) : TestAction()
    data class SetStatusFilter(val status: PersistentSet<ProviderTestStatus>) : TestAction()
    data class SetChecks(
        val checkHomepage: Boolean,
        val checkSearch: Boolean,
        val checkPlayback: Boolean,
    ) : TestAction()
}

class TestViewModel2 : ViewModel(), StateContainer<TestState> by DefaultStateContainer(TestState()),
    ActionHandler<TestAction> {
    private val dispatcher = MultiActiveQuery<Uuid>(Dispatchers.IO)

    /** A provider test is failed when it does not finish within this time. */
    private val providerTestTimeoutMs = 30_000L

    /** How many provider tests run at the same time during "Test all". */
    private val maxConcurrentTests = 20
    private val testSemaphore = Semaphore(maxConcurrentTests)

    /** The running "Test all" job, so Stop can cancel it. */
    private var runAllJob: Job? = null

    init {
        // Load the ticked checks (persisted per account); defaults are all on.
        CloudStreamApp.context?.let { ctx ->
            val settings = accountAppSettings(ctx)
            val savedFilter = settings.general.testStatusFilter.get()
                .mapNotNull { name -> ProviderTestStatus.entries.firstOrNull { it.name == name } }
                .toPersistentSet()
            updateState {
                val newFiltering = filtering.setStatus(savedFilter)
                copy(
                    checkHomepage = settings.general.testCheckHomepage.get(),
                    checkSearch = settings.general.testCheckSearch.get(),
                    checkPlayback = settings.general.testCheckPlayback.get(),
                    filtering = newFiltering,
                    items = items.filteringBy(newFiltering),
                )
            }
        }
    }

    override fun onAction(action: TestAction) {
        when (action) {
            TestAction.Cancel -> {
                viewModelScope.launch {
                    runAllJob?.cancel()
                    runAllJob = null
                    dispatcher.cancelAll()
                }
            }

            TestAction.Start -> {
                // Nothing ticked: nothing to check.
                if (state.value.checkHomepage || state.value.checkSearch || state.value.checkPlayback) {
                    runAllJob?.cancel()
                    runAllJob = viewModelScope.launch {
                        runAll()
                    }
                }
            }

            is TestAction.StartSingle -> {
                viewModelScope.launch {
                    runSingleTest(action.uuid)
                }
            }

            is TestAction.CancelSingle -> {
                viewModelScope.launch {
                    dispatcher.cancelOne(action.uuid)
                }
            }

            is TestAction.ClearSingle -> {
                viewModelScope.launch {
                    /** Replace the existing work by cancelling and then clearing */
                    dispatcher.launch(action.uuid) {
                        updateState {
                            copy(items = items.updating(action.uuid) {
                                copy(
                                    log = log.cleared(),
                                    highestLogLevel = LogLevel.Verbose,
                                    result = null
                                )
                            })
                        }
                    }
                }
            }

            is TestAction.DeleteSingle -> {
                viewModelScope.launch {
                    deleteSingle(action.uuid)
                }
            }

            TestAction.DeleteFailed -> {
                viewModelScope.launch {
                    deleteFailed()
                }
            }

            TestAction.ClearDeleteFeedback -> {
                updateState {
                    copy(deleteFeedback = null)
                }
            }

            is TestAction.SetChecks -> {
                updateState {
                    copy(
                        checkHomepage = action.checkHomepage,
                        checkSearch = action.checkSearch,
                        checkPlayback = action.checkPlayback,
                    )
                }
                // Persist the ticked checks (per account) so they survive restarts.
                CloudStreamApp.context?.let { ctx ->
                    val settings = accountAppSettings(ctx)
                    settings.general.testCheckHomepage.set(action.checkHomepage)
                    settings.general.testCheckSearch.set(action.checkSearch)
                    settings.general.testCheckPlayback.set(action.checkPlayback)
                }
            }

            is TestAction.Init -> {
                updateState {
                    /** We do a reverse map lookup here to keep the old data and insert new elements */
                    val inverseMap = internalApis.map { entry -> entry.value to entry.key }.toMap()

                    val newInternalApis =
                        /** Make sure it is distinct to avoid possible runtime crashes */
                        action.apis.distinct()
                            /** Keep the old uuid if it exists */
                            .associateBy { api -> inverseMap[api] ?: Uuid.random() }
                            .toPersistentMap()

                    /** By default, they are idle, but we also keep the old data */
                    val newData = (newInternalApis.mapValues { entry ->
                        // val pluginInstance = (entry.value.sourcePlugin?.let { PluginManager.plugins[it] } as? Plugin)?.filename
                        // There is no way to get the icon without a get request...
                        ImmutableTestResult(
                            language = entry.value.lang,
                            name = entry.value.name,
                            plugin = null, // The readable plugin name is wonky af to get
                            uuid = entry.key,
                            sourcePlugin = entry.value.sourcePlugin,
                        )
                    } + items.data).toPersistentMap()

                    copy(
                        internalApis = newInternalApis,
                        items = items.setTo(newData),
                    )
                }
            }

            is TestAction.Search -> {
                updateState {
                    val newFiltering = filtering.setQuery(action.query)
                    copy(filtering = newFiltering, items = items.filteringBy(newFiltering))
                }
            }

            is TestAction.SetStatusFilter -> {
                updateState {
                    val newFiltering = filtering.setStatus(action.status)
                    copy(filtering = newFiltering, items = items.filteringBy(newFiltering))
                }
                // Persist the status filter (per account) so it survives restarts.
                CloudStreamApp.context?.let { ctx ->
                    accountAppSettings(ctx).general.testStatusFilter
                        .set(action.status.map { it.name }.toSet())
                }
            }
        }
    }

    /**
     * Tests every provider at the same time instead of one by one.
     * Up to [maxConcurrentTests] run together; each one fails when it
     * takes longer than [providerTestTimeoutMs], so a few dead or very
     * slow providers can no longer hold up the whole batch.
     */
    private suspend fun runAll() {
        val apis = state.value.items.sorted
        coroutineScope {
            apis.map { uuid ->
                async(Dispatchers.IO) {
                    testSemaphore.withPermit {
                        executeTest(uuid)
                    }
                }
            }.awaitAll()
        }
        runAllJob = null
    }

    /** Runs one provider test in the caller's coroutine, with a timeout. */
    private suspend fun executeTest(uuid: Uuid) {
        val options = ProviderTestOptions(
            checkHomepage = state.value.checkHomepage,
            checkSearch = state.value.checkSearch,
            checkPlayback = state.value.checkPlayback,
        )
        // Nothing ticked: nothing to check.
        if (!options.checkHomepage && !options.checkSearch && !options.checkPlayback) return

        val internalApi = state.value.internalApis[uuid] ?: return

        updateState {
            val newItems = items.updating(uuid) {
                copy(
                    isLoading = true,
                    log = persistentListOf(),
                    highestLogLevel = LogLevel.Verbose,
                    result = null,
                )
            }
            copy(
                /**
                 * We assume that runSingleProviderTest will not crash, so the final updateState
                 * will always be called and decrement this
                 * */
                activeQueries = activeQueries + 1,
                items = newItems
            )
        }

        val logger = object : Log {
            override fun log(item: LogItem) {
                updateState {
                    copy(items = items.updating(uuid) {
                        addMessage(item)
                    })
                }
            }
        }

        val result = try {
            withTimeout(providerTestTimeoutMs) {
                runSingleProviderTest(internalApi, logger, options)
            }
        } catch (e: TimeoutCancellationException) {
            logger.e("Test", "Timed out after ${providerTestTimeoutMs / 1000} seconds")
            TestResultProvider(false, e)
        }

        updateState {
            copy(
                activeQueries = activeQueries - 1,
                items = items.updating(uuid) {
                    copy(
                        isLoading = false,
                        result = result,
                        /** Only set the log level when done to prevent items from sorting directly */
                        highestLogLevel = log.fold(
                            highestLogLevel
                        ) { acc, item -> acc.highestLogLevel(item.level) }
                    )
                })
        }
    }

    /** Delete the plugin file behind one provider and remove its row, if any. Returns true when removed. */
    private suspend fun deleteSingle(uuid: Uuid): Boolean {
        val api = state.value.internalApis[uuid] ?: return false
        val path = api.sourcePlugin ?: return false
        val success = withContext(Dispatchers.IO) {
            PluginManager.deletePlugin(File(path))
        }
        if (success) {
            updateState {
                copy(
                    internalApis = internalApis.remove(uuid),
                    items = items.removing(uuid),
                    deleteFeedback = 1,
                )
            }
        }
        return success
    }

    /** Delete every tested provider whose result is failed (Error/Fatal) and remove their rows. */
    private suspend fun deleteFailed() {
        val failedUuids = state.value.items.data.values
            .filter { it.result != null && (it.highestLogLevel == LogLevel.Error || it.highestLogLevel == LogLevel.Fatal) }
            .map { it.uuid }

        var deleted = 0
        for (uuid in failedUuids) {
            val api = state.value.internalApis[uuid] ?: continue
            val path = api.sourcePlugin ?: continue
            val success = withContext(Dispatchers.IO) {
                PluginManager.deletePlugin(File(path))
            }
            if (success) {
                deleted++
                updateState {
                    copy(
                        internalApis = internalApis.remove(uuid),
                        items = items.removing(uuid),
                    )
                }
            }
        }
        if (deleted > 0) {
            updateState {
                copy(deleteFeedback = deleted)
            }
        }
    }

    private suspend fun runSingleTest(uuid: Uuid) {
        dispatcher.launch(uuid) {
            executeTest(uuid)
        }
    }
}