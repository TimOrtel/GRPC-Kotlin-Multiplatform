package io.github.timortel.kotlin_multiplatform_grpc_plugin.test

import io.github.timortel.kmpgrpc.core.*
import io.github.timortel.kmpgrpc.core.metadata.Key
import io.github.timortel.kmpgrpc.core.metadata.Metadata
import io.github.timortel.kmpgrpc.test.InterceptorMessage
import io.github.timortel.kmpgrpc.test.InterceptorServiceStub
import io.github.timortel.kmpgrpc.test.RpcErrorInfo
import io.github.timortel.kmpgrpc.test.RpcStatus
import io.github.timortel.kotlin_multiplatform_grpc_plugin.test.integration.InterceptorTest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

abstract class NativeJvmInterceptorTest : InterceptorTest(), ServerTestImpl {

    override val isJavaScript: Boolean
        get() = false

    /**
     * Tests that the happens-before behavior is not violated for client side streaming calls
     */
    @Test
    fun testInterceptorInternalCallOrderClientStreaming() = runTest {
        val interceptor = CheckCallOrderInterceptor(isClientStream = true, isServerStream = false, isJs = false)

        val channel = Channel.Builder
            .forAddress(address, port)
            .usePlaintext()
            .withInterceptors(interceptor)
            .build()

        val message = InterceptorMessage(a = 1)

        InterceptorServiceStub(channel)
            .clientStream(flow {
                emit(message)
                emit(message)
                emit(message)
            })

        assertEquals(InterceptorLifecycleStatus.CLOSED, interceptor.lifecycleStatus.value)
    }

    /**
     * Tests that the happens-before behavior is not violated for bidi streaming calls
     */
    @Test
    fun testInterceptorInternalCallOrderBidiStreaming() = runTest {
        val interceptor = CheckCallOrderInterceptor(isClientStream = true, isServerStream = true, isJs = false)

        val channel = Channel.Builder
            .forAddress(address, port)
            .usePlaintext()
            .withInterceptors(interceptor)
            .build()

        val message = InterceptorMessage(a = 1)

        InterceptorServiceStub(channel)
            .bidiStream(flow {
                emit(message)
                emit(message)
                emit(message)
            })
            .toList()

        assertEquals(InterceptorLifecycleStatus.CLOSED, interceptor.lifecycleStatus.value)
    }

    @Test
    fun testFailedUnaryRpcCallsOnCloseWithStatusDetailsTrailersOnly() = runTest {
        testFailedUnaryRpcCallsOnCloseWithStatusDetails { stub ->
            stub.failWithStatusDetailsTrailersOnly(InterceptorMessage(a = 1))
        }
    }

    @Test
    fun testFailedUnaryRpcCallsOnCloseWithStatusDetailsSeparateTrailers() = runTest {
        testFailedUnaryRpcCallsOnCloseWithStatusDetails { stub ->
            stub.failWithStatusDetailsSeparateTrailers(InterceptorMessage(a = 1))
        }
    }

    private suspend fun testFailedUnaryRpcCallsOnCloseWithStatusDetails(
        call: suspend (InterceptorServiceStub) -> Unit
    ) {
        val statusDetailsKey = Key.BinaryKey("grpc-status-details-bin")
        val modifiedMessage = "Modified by interceptor"

        var onCloseCallCount = 0
        var receivedStatus: Status? = null
        var receivedTrailers: Metadata? = null

        val interceptor = object : CallInterceptor {
            override fun onClose(
                methodDescriptor: MethodDescriptor,
                status: Status,
                trailers: Metadata
            ): Pair<Status, Metadata> {
                onCloseCallCount += 1
                receivedStatus = status
                receivedTrailers = trailers
                return Status(Code.ABORTED, modifiedMessage) to trailers
            }
        }

        val channel = Channel.Builder
            .forAddress(address, port)
            .usePlaintext()
            .withInterceptors(interceptor)
            .build()

        val exception = assertFailsWith<StatusException> {
            call(InterceptorServiceStub(channel))
        }

        assertEquals(1, onCloseCallCount, "Expected onClose to be called once")
        assertEquals(Code.FAILED_PRECONDITION, receivedStatus?.code)
        assertEquals("Precondition failed", receivedStatus?.statusMessage)

        val detailsBytes = assertNotNull(
            receivedTrailers?.get(statusDetailsKey),
            "Expected trailers to contain grpc-status-details-bin"
        )
        val rpcStatus = RpcStatus.deserialize(detailsBytes)
        assertEquals(Code.FAILED_PRECONDITION.value, rpcStatus.code)
        assertEquals("Precondition failed", rpcStatus.message)
        assertEquals(1, rpcStatus.detailsList.size)

        val detail = rpcStatus.detailsList.single()
        assertEquals("type.googleapis.com/google.rpc.ErrorInfo", detail.typeUrl)

        val errorInfo = RpcErrorInfo.deserialize(detail.value)
        assertEquals("PRECONDITION_FAILED_REASON", errorInfo.reason)
        assertEquals("test.example.com", errorInfo.domain)
        assertEquals(mapOf("key" to "value"), errorInfo.metadataMap)

        assertEquals(Code.ABORTED, exception.status.code)
        assertEquals(modifiedMessage, exception.status.statusMessage)
    }
}
