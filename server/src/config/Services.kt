package org.example.tinder.server.config

import org.example.tinder.server.integration.FirebaseIdentity
import org.example.tinder.server.integration.OllamaClient
import org.example.tinder.server.repository.AccountDeletionRepository
import org.example.tinder.server.repository.BlockRepository
import org.example.tinder.server.repository.ConversationRepository
import org.example.tinder.server.repository.InteractionRepository
import org.example.tinder.server.repository.MatchRepository
import org.example.tinder.server.repository.ReportRepository
import org.example.tinder.server.repository.SubscriptionRepository
import org.example.tinder.server.repository.SwipeRepository
import org.example.tinder.server.repository.SystemRepository
import org.example.tinder.server.repository.UserRepository
import org.example.tinder.server.service.AccountDeletionService
import org.example.tinder.server.service.AuthService
import org.example.tinder.server.service.BlockService
import org.example.tinder.server.service.ConversationService
import org.example.tinder.server.service.DiscoveryService
import org.example.tinder.server.service.HealthService
import org.example.tinder.server.service.HelpService
import org.example.tinder.server.service.MatchService
import org.example.tinder.server.service.PhotoService
import org.example.tinder.server.service.RecommendationService
import org.example.tinder.server.service.ReportService
import org.example.tinder.server.service.SubscriptionService
import org.example.tinder.server.service.SwipeService
import org.example.tinder.server.service.UserService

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
