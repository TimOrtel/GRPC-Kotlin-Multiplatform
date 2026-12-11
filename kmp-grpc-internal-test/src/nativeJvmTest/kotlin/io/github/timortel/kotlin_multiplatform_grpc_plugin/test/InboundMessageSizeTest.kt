package io.github.timortel.kotlin_multiplatform_grpc_plugin.test

import io.github.timortel.kmpgrpc.core.Channel
import io.github.timortel.kmpgrpc.core.DEFAULT_MAX_INBOUND_MESSAGE_SIZE
import io.github.timortel.kmpgrpc.core.StatusException
import io.github.timortel.kmpgrpc.test.TestServiceStub
import io.github.timortel.kmpgrpc.test.simpleMessage
import io.github.timortel.kotlin_multiplatform_grpc_plugin.test.integration.ServerTest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

abstract class InboundMessageSizeTest : ServerTest, ServerTestImpl {

    private val defaultMaxSize = DEFAULT_MAX_INBOUND_MESSAGE_SIZE

    @Test
    fun testDefaultInboundMessageSizeRejectsLargeResponse() = runTest {
        val channel = Channel.Builder.forAddress(address, port)
            .usePlaintext()
            .build()

        val largePayload = "A".repeat(defaultMaxSize + 1)
        val message = simpleMessage { field1 = largePayload }

        val stub = TestServiceStub(channel)

        assertFailsWith<StatusException> {
            stub.simpleRpc(message)
        }
    }

    @Test
    fun testCustomInboundMessageSizeAcceptsLargeResponse() = runTest {
        val customMaxSize = 8 * 1024 * 1024 // 8MB

        val channel = Channel.Builder.forAddress(address, port)
            .usePlaintext()
            .withMaxInboundMessageSize(customMaxSize)
            .build()

        val largePayload = "A".repeat(defaultMaxSize + 1)
        val message = simpleMessage { field1 = largePayload }

        val stub = TestServiceStub(channel)

        val response = stub.simpleRpc(message)
        assertEquals(message, response)
    }

    @Test
    fun testCustomInboundMessageSizeRejectsLargeResponse() = runTest {
        val customMaxSize = 2 * 1024 * 1024 // 2MB

        val channel = Channel.Builder.forAddress(address, port)
            .usePlaintext()
            .withMaxInboundMessageSize(customMaxSize)
            .build()

        val largePayload = "A".repeat(defaultMaxSize + 1)
        val message = simpleMessage { field1 = largePayload }

        val stub = TestServiceStub(channel)

        assertFailsWith<StatusException> {
            stub.simpleRpc(message)
        }
    }
}
