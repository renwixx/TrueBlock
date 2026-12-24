package com.renwixx.trueadblocker.net

import java.security.SecureRandom
import java.security.cert.CertPathValidator
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CertAuthorityTest {
	@Test
	fun isIpv4Literal_validBoundaryAddresses_returnsTrue() {
		// Given-When-Then
		assertTrue(CertAuthority.isIpv4Literal("0.0.0.0"))
		assertTrue(CertAuthority.isIpv4Literal("127.0.0.1"))
		assertTrue(CertAuthority.isIpv4Literal("255.255.255.255"))
	}

	@Test
	fun isIpv4Literal_malformedOrOutOfRangeAddresses_returnsFalse() {
		// Given-When-Then
		assertFalse(CertAuthority.isIpv4Literal("256.0.0.1"))
		assertFalse(CertAuthority.isIpv4Literal("-1.0.0.1"))
		assertFalse(CertAuthority.isIpv4Literal("1.2.3"))
		assertFalse(CertAuthority.isIpv4Literal("1.2.3.4.5"))
		assertFalse(CertAuthority.isIpv4Literal("a.b.c.d"))
		assertFalse(CertAuthority.isIpv4Literal(""))
	}

	@Test
	fun isIpLiteral_validIpv4AndIpv6Formats_returnsTrue() {
		// Given-When-Then
		assertTrue(CertAuthority.isIpLiteral("1.1.1.1"))
		assertTrue(CertAuthority.isIpLiteral("::1"))
		assertTrue(CertAuthority.isIpLiteral("::"))
		assertTrue(CertAuthority.isIpLiteral("[2606:4700:4700::1111]"))
		assertTrue(CertAuthority.isIpLiteral("2001:0db8:85a3:0000:0000:8a2e:0370:7334"))
	}

	@Test
	fun isIpLiteral_malformedIpv6AndDomainNames_returnsFalse() {
		// Given-When-Then
		assertFalse(CertAuthority.isIpLiteral("2001::85a3::7334"))
		assertFalse(CertAuthority.isIpLiteral("2001:db8:1:2:3:4:5:6:7"))
		assertFalse(CertAuthority.isIpLiteral("2001:zzzz::1"))
		assertFalse(CertAuthority.isIpLiteral("2001:12345::1"))
		assertFalse(CertAuthority.isIpLiteral("example.com"))
	}

	@Test
	fun buildRootCaCertificate_generatedKeyPair_setsCaConstraintsAndSelfSigns() {
		// Given
		val caPair = CertAuthority.generateRsaPair()

		// When
		val actualCaCert = CertAuthority.buildRootCaCertificate(caPair)

		// Then
		assertTrue(actualCaCert.basicConstraints >= 0)
		assertTrue(actualCaCert.keyUsage[5])
		assertTrue(actualCaCert.keyUsage[6])
		actualCaCert.verify(actualCaCert.publicKey)
	}

	@Test
	fun buildLeafCertificate_dnsHostname_passesPkixValidationWithDnsSan() {
		// Given
		val caPair = CertAuthority.generateRsaPair()
		val caCert = CertAuthority.buildRootCaCertificate(caPair)
		val leafPair = CertAuthority.generateRsaPair()

		// When
		val actualLeaf = CertAuthority.buildLeafCertificate("www.google.com", caCert, caPair.private, leafPair, validityDays = 89)

		// Then
		assertArrayEquals(caCert.subjectX500Principal.encoded, actualLeaf.issuerX500Principal.encoded)
		assertEquals(-1, actualLeaf.basicConstraints)
		assertTrue(actualLeaf.extendedKeyUsage.contains("1.3.6.1.5.5.7.3.1"))
		actualLeaf.verify(caCert.publicKey)

		val actualSans = actualLeaf.subjectAlternativeNames
		assertNotNull(actualSans)
		assertEquals(2, actualSans.first()[0])
		assertEquals("www.google.com", actualSans.first()[1])

		val cf = CertificateFactory.getInstance("X.509")
		val params = PKIXParameters(setOf(TrustAnchor(caCert, null))).apply { isRevocationEnabled = false }
		CertPathValidator.getInstance("PKIX").validate(cf.generateCertPath(listOf(actualLeaf)), params)
	}

	@Test
	fun buildLeafCertificate_ipv4AndBracketedIpv6Literals_encodesIpAddressSan() {
		// Given
		val caPair = CertAuthority.generateRsaPair()
		val caCert = CertAuthority.buildRootCaCertificate(caPair)
		val leafPair = CertAuthority.generateRsaPair()

		// When
		val actualIpv4Leaf = CertAuthority.buildLeafCertificate("1.1.1.1", caCert, caPair.private, leafPair)
		val actualIpv6Leaf = CertAuthority.buildLeafCertificate("[2606:4700:4700::1111]", caCert, caPair.private, leafPair)

		// Then
		assertEquals(7, actualIpv4Leaf.subjectAlternativeNames.first()[0])
		assertEquals("1.1.1.1", actualIpv4Leaf.subjectAlternativeNames.first()[1])
		actualIpv4Leaf.verify(caCert.publicKey)
		assertEquals(7, actualIpv6Leaf.subjectAlternativeNames.first()[0])
		actualIpv6Leaf.verify(caCert.publicKey)
	}

	@Test
	fun buildLeafCertificate_hostnameExceeding60CharsAndExcessValidity_keepsFullSanAndClampsValidity() {
		// Given
		val caPair = CertAuthority.generateRsaPair()
		val caCert = CertAuthority.buildRootCaCertificate(caPair)
		val leafPair = CertAuthority.generateRsaPair()
		val longHost = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.subdomain.example.com"

		// When
		val actualLeaf = CertAuthority.buildLeafCertificate(longHost, caCert, caPair.private, leafPair, validityDays = 999)

		// Then
		assertEquals(longHost, actualLeaf.subjectAlternativeNames.first()[1])
		val actualValidityMs = actualLeaf.notAfter.time - actualLeaf.notBefore.time
		assertTrue(actualValidityMs in (397L * 86_400_000L)..(399L * 86_400_000L))
	}

	@Test
	fun generateRandomPassword_consecutiveCalls_returnsUnique24CharPasswords() {
		// Given
		val rng = SecureRandom()

		// When
		val actualFirst = String(CertAuthority.generateRandomPassword(rng))
		val actualSecond = String(CertAuthority.generateRandomPassword(rng))

		// Then
		assertEquals(24, actualFirst.length)
		assertEquals(24, actualSecond.length)
		assertNotEquals(actualFirst, actualSecond)
	}
}
