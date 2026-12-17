package com.sebxcode.vibely.live

import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.ui.*
import kotlin.random.Random

private fun Exception.retryable() = this is kotlinx.io.IOException ||
    this is io.ktor.client.plugins.HttpRequestTimeoutException ||
    (this is ApiFailure && (status == 408 || status == 429 || status in 500..599))

class LiveState(
    val api: VibelyApi,
    private val scope: CoroutineScope,
    private val preferences: DevicePreferences = MemoryPreferences
) {
    internal val push = PushRegistration(api)
    init { api.onSignOut = { push.signOut(scope) } }
    internal val inbox = ActivityInbox(api)
    internal var noticeTarget by mutableStateOf<ActivityNotice?>(null)
    var restoring by mutableStateOf(api.isVibely && api.vault != null)
        private set
    var restorePending by mutableStateOf(false)
        private set

    suspend fun restore() {
        if (busy || authenticated) return
        restoring = true
        error = null
        val version = revision
        try {
            authenticated = api.restoreSession()
            restorePending = false
            if (authenticated) loadAccount()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (version != revision) return
            if (e is ApiFailure && e.status == 401) {
                signOut()
                error = e.message
            } else {
                restorePending = api.session == null
                error = api.copy("Reconnexion impossible pour le moment. Réessaie dans un instant.",
                    "Can’t reconnect right now. Try again shortly.")
            }
        } finally { restoring = false }
    }

    private var dataSaver by mutableStateOf(preferences.get("dataSaver") ?: false)
    var saveData: Boolean
        get() = dataSaver
        set(enabled) {
            dataSaver = enabled
            preferences.set("dataSaver",enabled)
        }
    var verification by mutableStateOf<VerificationState?>(null)
    var showVerification by mutableStateOf(false)
    val canParticipate get() = verification?.status == VerificationStatus.APPROVED
    val canReadFeed get() = canParticipate || (api.isVibely && verification != null &&
        verification?.status != VerificationStatus.SUSPENDED && verification?.status != VerificationStatus.OUT_OF_RANGE)

    fun navigateTo(target: Destination) {
        if (target == Destination.Feed || target == Destination.Profile || canParticipate) {
            destination = target
        } else showVerification = true
    }

    suspend fun checkPendingReview() {
        if (busy || !authenticated || verification?.status != VerificationStatus.PENDING) return
        val version = revision
        val updated = try { api.verification() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            if (version == revision && api.session == null) authenticated = false
            return
        }
        if (version != revision || updated.status == VerificationStatus.PENDING) return
        action {
            loadAccount()
            if (canParticipate) notice = api.copy("Âge vérifié ! Tu peux maintenant publier, commenter et liker.", "Age verified! You can now post, comment and like.")
        }
    }
    var actionFailures by mutableIntStateOf(0)
        private set
    var arrivingPostId by mutableStateOf<String?>(null)
    var feed by mutableStateOf<List<CommunityPost>>(emptyList())
    var accountDeletionPending by mutableStateOf(false)
    var profileDraft: ProfileDraft? = null
    var recommendationQuery by mutableStateOf<String?>(null)
    val readReceipts=mutableSetOf<String>()
    var waitingForConfirmation by mutableStateOf(false)
    var authenticated by mutableStateOf(false)
    var needsProfile by mutableStateOf(false)
    var me by mutableStateOf<UserProfileResponse?>(null)
    var destination by mutableStateOf(Destination.Feed)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var profiles by mutableStateOf<List<DiscoveryProfile>>(emptyList())
    var nextCursor by mutableStateOf<String?>(null)
    var discoveryUnavailable by mutableStateOf(false)
        private set
    var locationRequired by mutableStateOf(false)
    var category by mutableStateOf<String?>(null)
    var conversations by mutableStateOf<List<ConversationResponse>>(emptyList())
    var selected by mutableStateOf<ConversationResponse?>(null)
    val drafts = mutableStateMapOf<String,String>()
    val messages = mutableStateMapOf<String,List<MessageResponse>>()
    private val outbox = MessageOutbox(if (api.isVibely) api.vault else null)
    val failed get() = outbox.items
    private var reloadPending by mutableStateOf(false)
    internal var sendingChat by mutableStateOf<String?>(null)
        private set
    internal val recoveryNeeded get() = api.isVibely && !needsProfile &&
        (restorePending || (authenticated && (reloadPending || (canParticipate && failed.isNotEmpty()))))
    val photos = mutableStateMapOf<String,Int>()
    private var revision = 0L
    fun action(work: suspend ()->Unit) {
        if(busy) return
        revision++;busy=true;error=null;notice=null
        scope.launch {
            try {work()} catch(e: CancellationException) {throw e} catch(e: Exception) {
                actionFailures++
                if(e is ApiFailure && e.code=="account_deleting") accountDeletionPending=true
                error = when (e) {
                    is ApiFailure -> e.message
                    is IllegalArgumentException -> api.copy("Vérifie ta saisie et réessaie.", "Check what you entered and try again.")
                    is kotlinx.io.IOException -> api.copy("Impossible de joindre Vibely. Réessaie dans un instant.", "Can't reach Vibely. Try again in a moment.")
                    else -> api.copy("Une erreur est survenue. Réessaie dans un instant.", "Something went wrong. Try again.")
                }
                if(api.session==null) authenticated=false
            } finally {busy=false}
        }
    }
    fun login(email: String,password: String,create: Boolean) = action {
        try { api.signIn(email,password,create) }
        catch (e: ApiFailure) {
            if (e.code!="confirmation") throw e
            waitingForConfirmation=true
            return@action
        }
        inbox.clear()
        noticeTarget = null
        profileDraft=null;recommendationQuery=null;readReceipts.clear()
        viewingSaved=false;savedPosts=emptyList();arrivingPostId=null;verification=null;showVerification=false;feed=emptyList();destination=Destination.Feed
        me=null;needsProfile=false;profiles=emptyList();conversations=emptyList();selected=null
        drafts.clear();messages.clear();outbox.detach();photos.clear();category=null;nextCursor=null
        authenticated=true
        loadAccount()
        if (api.storageIssue) error = api.copy("Session disponible uniquement pour cette ouverture.",
            "Your session is available only until the app closes.")
    }
    var savedPosts by mutableStateOf<List<CommunityPost>>(emptyList())
    var viewingSaved by mutableStateOf(false)
    var moreSaved by mutableStateOf(false)
        private set

    suspend fun loadBookmarks(append: Boolean = false) {
        val page = api.savedFeed(if (append) savedPosts.lastOrNull()?.id else null)
        savedPosts = if (append) (savedPosts + page).distinctBy { it.id } else page
        moreSaved = page.size == 20
    }

    suspend fun changeBookmark(post: CommunityPost) {
        api.setSaved(post.id, !post.saved)
        feed = feed.map { if (it.id == post.id) it.copy(saved = !post.saved) else it }
        if (post.saved) {
            savedPosts = savedPosts.filterNot { it.id == post.id }
            if (viewingSaved && savedPosts.isEmpty() && moreSaved) loadBookmarks()
        }
    }

    suspend fun reactTo(post: CommunityPost) {
        api.react(post.id)
        fun update(current: CommunityPost) = if (current.id != post.id) current else current.copy(
            reacted = !current.reacted,
            reactions = (current.reactions + if (current.reacted) -1 else 1).coerceAtLeast(0)
        )
        feed = feed.map(::update)
        savedPosts = savedPosts.map(::update)
    }

    suspend fun sharePost(postId: String, conversationId: String, clientId: String) {
        // Only a reference goes into chat. Recheck visibility on send and again on open.
        api.getPost(postId)
        val response = api.send(conversationId, SendMessageRequest(sharedPostReference(postId), clientId))
        recordMessage(conversationId, response)
        notice = api.copy("Publication partagée.", "Post shared.")
    }

    suspend fun loadAccount() {
        reloadPending = false
        try {
            fetchAccount()
        } catch (e: CancellationException) {
            reloadPending = authenticated
            throw e
        }
        catch (e: Exception) {
            reloadPending = e.retryable()
            throw e
        }
    }

    private suspend fun fetchAccount() {
        try {me=api.me();needsProfile=false} catch(e: ApiFailure) {
            if(e.status==404) {needsProfile=true;return} else throw e
        }
        verification = api.verification()
        if (api.isVibely && canParticipate) outbox.bind(requireNotNull(api.session).uid)
        if (!canParticipate) {
            if (api.isVibely) {
                drafts.clear()
                runCatching { outbox.discard() }.onFailure { error = api.copy(
                    "Impossible d’effacer les envois en attente.", "Couldn’t clear queued messages.") }
            }
            inbox.clear()
            viewingSaved = false
            savedPosts = emptyList()
            if (destination != Destination.Profile) destination = Destination.Feed
            profiles = emptyList()
            conversations = emptyList()
            selected = null
            messages.clear()
        } else showVerification = false
        if (!canReadFeed) {
            feed = emptyList()
            return
        }
        val failures=mutableListOf<String>()
        suspend fun section(label: String, work: suspend ()->Unit) {
            try {work()} catch(e: CancellationException) {throw e} catch(e: Exception) {
                if(api.session==null) throw e
                if (e.retryable()) reloadPending = true
                failures+=label
            }
        }
        section("Fil") {feed = api.feed()}
        if (canParticipate) {
            if (viewingSaved) {
                savedPosts = emptyList()
                section("Favoris") { loadBookmarks() }
            }
            section("Découverte") {loadDiscovery()}
            section("Conversations") {conversations=api.conversations()}
        }
        if(failures.isNotEmpty()) error=api.copy("Chargement incomplet : ${failures.joinToString()}. Appuie sur Actualiser.", "Some sections couldn’t load. Tap Refresh to try again.")
    }
    suspend fun loadDiscovery(append: Boolean=false) {
        val query=recommendationQuery
        val cursor = if (append) nextCursor else null
        val page = try {
            if (query == null) api.discovery(cursor, category) else {
                val result = api.recommend(query, cursor)
                DiscoveryResponse(result.profiles, result.nextCursor, result.locationRequired)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            discoveryUnavailable = true
            throw e
        }
        discoveryUnavailable = false
        profiles=if(append) (profiles+page.profiles).distinctBy {it.user.uid} else page.profiles
        nextCursor=page.nextCursor;locationRequired=page.locationRequired
    }
    suspend fun refreshEmptyDiscovery() {
        if (busy || !authenticated || me?.isActive != true || profiles.isNotEmpty() ||
            category != null || recommendationQuery != null) return
        val version = revision
        val page = try {
            api.discovery()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (version == revision) {
                discoveryUnavailable = true
                if (api.session == null) authenticated = false
            }
            return
        }
        if (version != revision || profiles.isNotEmpty() || category != null || recommendationQuery != null) return
        profiles = page.profiles
        nextCursor = page.nextCursor
        discoveryUnavailable = false
    }
    fun open(conversation: ConversationResponse) = action {
        selected=conversation;destination=Destination.Messages
        messages[conversation.id]=api.messages(conversation.id)
    }
    private var pollError: String? = null
    suspend fun poll() {
        if(busy || !authenticated || needsProfile) return
        val version=revision
        val current=selected
        try {
            val updated=api.conversations()
            val incoming=if(current!=null && updated.any {it.id==current.id}) api.messages(current.id) else null
            if(busy || revision!=version || selected?.id!=current?.id) return
            if (error == pollError) error = null
            pollError = null
            conversations=updated
            if(current!=null) {
                if(incoming==null) {selected=null;messages.remove(current.id)}
                else messages[current.id]=incoming
            }
        } catch(e: CancellationException) {throw e} catch(e: Exception) {
            if(busy || revision!=version) return
            error=if(e is ApiFailure) e.message else api.copy("Actualisation interrompue. Nouvelle tentative automatique dans quelques secondes.", "Couldn’t refresh. We’ll retry in a few seconds.")
            pollError = error
            if(e is ApiFailure && e.status in listOf(403,404,409)) selected=null
            if(api.session==null) authenticated=false
        }
    }
    fun send(conversationId: String,retry: Boolean=false) = action {
        if (sendingChat != null || (api.isVibely && !canParticipate)) return@action
        val uid = api.session?.uid ?: return@action
        val request=if(retry) failed[conversationId] ?: return@action else {
            if (conversationId in failed) return@action
            val text=drafts[conversationId]?.trim().orEmpty()
            if(text.isEmpty()) return@action
            SendMessageRequest(text, "${kotlin.time.Clock.System.now().toEpochMilliseconds()}-${Random.nextLong().toULong()}")
        }
        if (!retry) outbox.enqueue(uid,conversationId,request)
        deliver(conversationId,request)
    }
    internal fun sendChatAttachment(chat: String, attachment: ChatAttachment, onSent: () -> Unit) = action {
        if (!api.isVibely || !canParticipate || selected?.id != chat || sendingChat != null) return@action
        val owner = api.session?.uid ?: return@action
        val version = revision
        sendingChat = chat
        try {
            val response = api.sendChatAttachment(chat, attachment)
            if (revision == version && api.session?.uid == owner) {
                recordMessage(chat, response)
                onSent()
            }
        } finally {
            sendingChat = null
        }
    }

    fun cancelPending(chat: String) = action {
        if (sendingChat != null) return@action
        val pending = failed[chat] ?: return@action
        outbox.remove(chat)
        if (drafts[chat].isNullOrBlank()) drafts[chat] = pending.content
    }

    private suspend fun deliver(chat: String, request: SendMessageRequest) {
        val owner = api.session?.uid ?: return
        sendingChat = chat
        try {
            val response = api.send(chat, request)
            if (api.session?.uid != owner || failed[chat] !== request) return
            recordMessage(chat, response)
            outbox.remove(chat)
            if (drafts[chat]?.trim() == request.content) drafts[chat] = ""
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (api.session?.uid == owner && failed[chat] === request && e is ApiFailure && !e.retryable()) {
                outbox.remove(chat)
                if (drafts[chat].isNullOrBlank()) drafts[chat] = request.content
            }
            throw e
        } finally { sendingChat = null }
    }

    internal suspend fun resumeWhenOnline() {
        if (!recoveryNeeded || busy || restoring) return
        val version = revision
        if (!api.reachable() || version != revision || busy || restoring || !recoveryNeeded) return
        if (restorePending) {
            restore()
            return
        }
        busy = true
        try {
            error = null
            if (reloadPending) loadAccount()
            if (!canParticipate || needsProfile) return
            for ((chat, request) in failed.toMap()) {
                if (version != revision || !authenticated || failed[chat] !== request) break
                deliver(chat, request)
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (version != revision) return
            if (api.session == null) signOut()
            error = (e as? ApiFailure)?.message ?: api.copy(
                "Reconnexion interrompue. Réessaie dans un instant.",
                "Reconnection interrupted. Try again shortly.")
        } finally { busy = false }
    }

    private fun recordMessage(conversationId: String, response: MessageResponse) {
        messages[conversationId]=(listOf(response)+messages[conversationId].orEmpty()).distinctBy {it.id}
        conversations=conversations.map {if(it.id==conversationId) it.copy(lastMessage=response.content,lastMessageAt=response.sentAt,lastMessageType=response.messageType) else it}
    }
    fun signOut() {
        restoring = false
        restorePending = false
        inbox.clear()
        noticeTarget = null
        revision++
        verification = null
        showVerification = false
        viewingSaved = false
        savedPosts = emptyList()
        arrivingPostId = null
        feed = emptyList()
        destination = Destination.Feed
        category = null
        nextCursor = null
        locationRequired = false
        discoveryUnavailable = false
        error = null
        notice = null
        api.signOut()
        if (api.storageIssue) error = api.copy("Impossible d’effacer la session de cet appareil.", "Couldn’t remove the session from this device.")
        accountDeletionPending=false;authenticated=false;needsProfile=false;me=null;profileDraft=null
        drafts.clear();messages.clear();outbox.detach();photos.clear();readReceipts.clear()
        reloadPending = false
        pollError = null
        sendingChat = null
        profiles=emptyList();conversations=emptyList();selected=null;recommendationQuery=null
    }
    suspend fun markVisibleRead(conversationId: String, visibleIds: Set<String>) {
        val incoming=messages[conversationId].orEmpty().filter {it.id in visibleIds && it.senderId!=api.session?.uid && it.readAt==null && it.id !in readReceipts}
        for(message in incoming) {
            try {
                api.markRead(conversationId, message.id)
                readReceipts += message.id
                if (inbox.items.any { it.kind == "MESSAGE" && it.id == message.id }) {
                    inbox.remove("MESSAGE", conversationId)
                }
            }
            catch(e: CancellationException) {throw e}
            catch(_: Exception) {return} // Retry on the next visibility/poll tick.
        }
    }
    fun safety(uid: String,action: String,reason: String,details: String,done: ()->Unit) = this.action {
        when(action) {
            "block" -> api.block(uid)
            "unmatch" -> api.unmatch(conversations.firstOrNull {it.otherUser.uid==uid}?.matchId ?: throw IllegalArgumentException("Connexion introuvable"))
            "report" -> api.report(uid,reason,details)
        }
        if(action!="report") {
            inbox.clear()
            photos.clear()
            profiles=profiles.filterNot {it.user.uid==uid}
            conversations.filter { it.otherUser.uid == uid }.forEach {
                outbox.remove(it.id)
                drafts.remove(it.id)
                messages.remove(it.id)
            }
            conversations=conversations.filterNot {it.otherUser.uid==uid}
            if(selected?.otherUser?.uid==uid) selected=null
        }
        notice = when (action) {
            "report" -> api.copy("Signalement transmis.", "Report sent.")
            "block" -> api.copy("Profil bloqué.", "Profile blocked.")
            else -> api.copy("Connexion retirée.", "Connection removed.")
        }
        done()
        if (action == "block" && api.isVibely) {
            savedPosts = emptyList()
            feed = emptyList()
            feed = api.feed()
        }
    }
}
