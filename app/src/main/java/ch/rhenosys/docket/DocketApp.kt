package ch.rhenosys.docket

import android.app.Application
import android.content.Context
import ch.rhenosys.docket.data.AppDatabase
import ch.rhenosys.docket.data.AppSettings
import ch.rhenosys.docket.data.Backup
import ch.rhenosys.docket.data.Repository
import ch.rhenosys.docket.media.MediaStore
import ch.rhenosys.docket.reminders.ReminderScheduler
import ch.rhenosys.docket.ui.common.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Simple manual dependency container. */
class Graph(context: Context) {
    val db = AppDatabase.create(context)
    val media = MediaStore(context)
    val settings = AppSettings(context)
    val reminders = ReminderScheduler(context)
    val repo = Repository(db, media, reminders)
    val backup = Backup(context, db, media, reminders)

    /** Application-wide scope for writes that must survive closing a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        appScope.launch { for (w in writes) runCatching { w() } }
    }

    /** Runs database writes one after another, in submission order. */
    fun write(block: suspend () -> Unit) {
        writes.trySend(block)
    }
}

class DocketApp : Application() {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        Res.context = this
        graph = Graph(this)
        graph.reminders.createChannel()
        graph.media.clearShareCache()
        graph.appScope.launch { graph.repo.cleanupOrphanedMedia() }
    }
}

val Context.graph: Graph get() = (applicationContext as DocketApp).graph
