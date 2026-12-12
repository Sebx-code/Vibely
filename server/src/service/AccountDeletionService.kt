package org.example.tinder.server.service

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.example.tinder.server.repository.AccountDeletionRepository

class AccountDeletionService(private val records: AccountDeletionRepository, private val deleteIdentity: suspend (String) -> Unit) {
    private val lock = Mutex()
    suspend fun resumePending() { records.pending().forEach { delete(it) } }
    suspend fun delete(uid: String) = lock.withLock {
        if (records.begin(uid)) {
            records.purge(uid)
            deleteIdentity(uid)
            records.finish(uid)
        }
    }
}
