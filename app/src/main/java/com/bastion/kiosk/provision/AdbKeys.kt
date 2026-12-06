package com.bastion.kiosk.provision

import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERNull
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Date

/**
 * The key pair and self-signed certificate for one setup attempt (research R3, R6).
 * Lives only in memory; a new one is generated for every [SelfProvisionSession].
 */
class AdbKeys private constructor(val privateKey: PrivateKey, val certificate: X509Certificate) {

    companion object {
        private const val SUBJECT = "CN=Bastion"
        private const val VALID_MS = 24L * 60 * 60 * 1000

        /** Generates an RSA-2048 key and a one-day self-signed certificate. Takes up to ~1 s. */
        fun generate(): AdbKeys {
            val random = SecureRandom()
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, random) }.generateKeyPair()
            val sha256Rsa = AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE)
            val now = System.currentTimeMillis()
            val tbs = V3TBSCertificateGenerator().apply {
                setSerialNumber(ASN1Integer(BigInteger(64, random)))
                setIssuer(X500Name(SUBJECT))
                setSubject(X500Name(SUBJECT))
                setStartDate(Time(Date(now - 60_000)))
                setEndDate(Time(Date(now + VALID_MS)))
                setSignature(sha256Rsa)
                setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(pair.public.encoded))
            }.generateTBSCertificate()
            val signature = Signature.getInstance("SHA256withRSA").run {
                initSign(pair.private)
                update(tbs.encoded)
                sign()
            }
            val der = DERSequence(
                ASN1EncodableVector().apply {
                    add(tbs)
                    add(sha256Rsa)
                    add(DERBitString(signature))
                },
            ).encoded
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(ByteArrayInputStream(der)) as X509Certificate
            return AdbKeys(pair.private, cert)
        }
    }
}
