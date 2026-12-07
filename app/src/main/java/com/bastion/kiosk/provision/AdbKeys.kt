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
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.RSAPublicKeySpec
import java.util.Date

/**
 * A key and a fresh one-day self-signed certificate for one connection (research R3).
 * Since 006 the key itself is stored ([StoredAdbKey]); adbd checks only the public key, never the
 * certificate's dates (006 research R3), so a new certificate per connection is fine.
 */
class AdbKeys private constructor(val privateKey: PrivateKey, val certificate: X509Certificate) {

    companion object {
        private const val SUBJECT = "CN=Bastion"
        private const val VALID_MS = 24L * 60 * 60 * 1000

        /** Generates an RSA-2048 key and a one-day self-signed certificate. Takes up to ~1 s. */
        fun generate(): AdbKeys = certify(generateKeyPair())

        /** A new RSA-2048 key pair. */
        fun generateKeyPair(): KeyPair =
            KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()

        /** A fresh one-day certificate for an existing RSA [key] (006 StoredAdbKey). */
        fun fromPrivateKey(key: PrivateKey): AdbKeys = certify(KeyPair(publicKeyOf(key), key))

        private fun publicKeyOf(key: PrivateKey): PublicKey {
            val crt = key as? RSAPrivateCrtKey ?: error("Stored key is not an RSA CRT key")
            return KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(crt.modulus, crt.publicExponent))
        }

        private fun certify(pair: KeyPair): AdbKeys {
            val random = SecureRandom()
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
