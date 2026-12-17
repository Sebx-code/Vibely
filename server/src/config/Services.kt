package com.sebxcode.vibely.server.config

import com.sebxcode.vibely.server.integration.FirebaseIdentity
import com.sebxcode.vibely.server.integration.OllamaClient
import com.sebxcode.vibely.server.repository.AccountDeletionRepository
import com.sebxcode.vibely.server.repository.BlockRepository
import com.sebxcode.vibely.server.repository.ConversationRepository
import com.sebxcode.vibely.server.repository.InteractionRepository
import com.sebxcode.vibely.server.repository.MatchRepository
import com.sebxcode.vibely.server.repository.ReportRepository
import com.sebxcode.vibely.server.repository.SubscriptionRepository
import com.sebxcode.vibely.server.repository.SwipeRepository
import com.sebxcode.vibely.server.repository.SystemRepository
import com.sebxcode.vibely.server.repository.UserRepository
import com.sebxcode.vibely.server.service.AccountDeletionService
import com.sebxcode.vibely.server.service.AuthService
import com.sebxcode.vibely.server.service.BlockService
import com.sebxcode.vibely.server.service.ConversationService
import com.sebxcode.vibely.server.service.DiscoveryService
import com.sebxcode.vibely.server.service.HealthService
import com.sebxcode.vibely.server.service.HelpService
import com.sebxcode.vibely.server.service.MatchService
import com.sebxcode.vibely.server.service.PhotoService
import com.sebxcode.vibely.server.service.RecommendationService
import com.sebxcode.vibely.server.service.ReportService
import com.sebxcode.vibely.server.service.SubscriptionService
import com.sebxcode.vibely.server.service.SwipeService
import com.sebxcode.vibely.server.service.UserService

class Services {
    private val system = SystemRepository()
    private val users = UserRepository()
    private val blocks = BlockRepository()
    private val matches = MatchRepository()
    private val identity = FirebaseIdentity()
    val deletions = AccountDeletionService(AccountDeletionRepository(), identity::delete)
    private val generator = System.getenv("RAG_MODEL")?.takeIf { it.isNotBlank() }?.let(::OllamaClient)
    val auth = AuthService(identity, system::hasDeletion)
    val health = HealthService(system::checkConnection)
    val profiles = UserService(users, blocks, deletions)
    val photos = PhotoService(users, blocks)
    val discovery = DiscoveryService(users, blocks, SwipeRepository(), matches)
    val swipe = SwipeService(InteractionRepository())
    val matching = MatchService(matches, users, blocks)
    val conversations = ConversationService(matches, ConversationRepository(), users, blocks)
    val blocking = BlockService(blocks)
    val reporting = ReportService(ReportRepository())
    val subscriptions = SubscriptionService(SubscriptionRepository())
    val help = HelpService(requireNotNull(javaClass.getResource("/help.md")).readText(), generator?.let { it::generate })
    val recommendations = RecommendationService(discovery, generator)
}
