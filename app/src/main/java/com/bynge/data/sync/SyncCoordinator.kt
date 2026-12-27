package com.bynge.data.sync

import kotlinx.coroutines.sync.Mutex

/**
 * Shared cross-engine coordination primitives for trackers (Trakt.tv / Simkl).
 *
 * Lock ordering (strict 2-level DAG, deadlock-free):
 *   engine-private syncMutex -> SyncCoordinator.dataMutex
 */
object SyncCoordinator {
    val dataMutex = Mutex()
}
