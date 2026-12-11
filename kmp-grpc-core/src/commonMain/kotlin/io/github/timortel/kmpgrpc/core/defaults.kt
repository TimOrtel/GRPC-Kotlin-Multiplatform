package io.github.timortel.kmpgrpc.core

import io.github.timortel.kmpgrpc.shared.internal.InternalKmpGrpcApi

@InternalKmpGrpcApi
const val DEFAULT_MAX_INBOUND_MESSAGE_SIZE: Int = 4 * 1024 * 1024 // 4MB
