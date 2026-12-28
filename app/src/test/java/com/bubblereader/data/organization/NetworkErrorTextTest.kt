package com.bubblereader.data.organization

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkErrorTextTest {

    @Test
    fun describesCommonNetworkFailuresInReadableRussian() {
        assertTrue(describeNetworkError(UnknownHostException("en.wikipedia.org")).contains("DNS"))
        assertTrue(describeNetworkError(SocketTimeoutException("Read timed out")).contains("таймаут"))
        assertTrue(describeNetworkError(SSLHandshakeException("PKIX path building failed")).contains("TLS/SSL"))
    }
}
