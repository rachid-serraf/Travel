package com.travel.auth.security

import spock.lang.Specification
import spock.lang.Unroll

import java.lang.reflect.InvocationTargetException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.util.Base64

class JwtKeyProviderSpec extends Specification {

    @Unroll
    def 'generates ephemeral RSA key pair when private key is missing (#privateValue)'() {
        when:
        def provider = new JwtKeyProvider(privateValue, null)

        then:
        provider.getKeyId() != null
        provider.getPublicKey() != null
        provider.getRsaKey().isPrivate()
        !provider.getPublicJwk().isPrivate()
        provider.getPublicJwkSet().getKeys().size() == 1
        provider.getPublicJwk().getKeyID() == provider.getKeyId()

        where:
        privateValue << [null, '', '   ']
    }

    @Unroll
    def 'derives public key from private key when public key is missing (#publicValue)'() {
        given:
        def pair = generateKeyPair()
        def privateKeyBase64 = Base64.getEncoder().encodeToString(pair.private.encoded)

        when:
        def provider = new JwtKeyProvider(privateKeyBase64, publicValue)

        then:
        provider.getPublicKey() == pair.public

        where:
        publicValue << [null, '', '   ']
    }

    def 'loads PEM-formatted private and public keys'() {
        given:
        def pair = generateKeyPair()
        def privatePem = toPem('PRIVATE KEY', pair.private.encoded).replace('\n', '\\n')
        def publicPem = toPem('PUBLIC KEY', pair.public.encoded)

        when:
        def provider = new JwtKeyProvider(privatePem, publicPem)

        then:
        provider.getPublicKey() == pair.public
        provider.getKeyId() != null
        provider.getRsaKey().getKeyID() == provider.getKeyId()
    }

    def 'fails clearly when key material is invalid'() {
        when:
        new JwtKeyProvider('!!!!', '!!!!')

        then:
        def ex = thrown(IllegalStateException)
        ex.message == 'Failed to configure RSA JWT signing key'
    }

    def 'rejects private keys without CRT parameters when deriving public keys'() {
        given:
        def method = JwtKeyProvider.getDeclaredMethod('derivePublicKey', RSAPrivateKey)
        method.accessible = true
        def privateKey = Stub(RSAPrivateKey)

        when:
        method.invoke(null, privateKey)

        then:
        def ex = thrown(InvocationTargetException)
        ex.cause instanceof IllegalStateException
        ex.cause.message ==
                'JWT public key is required when the private key does not contain CRT parameters'
    }

    private static KeyPair generateKeyPair() {
        def generator = KeyPairGenerator.getInstance('RSA')
        generator.initialize(2048)
        return generator.generateKeyPair()
    }

    private static String toPem(String type, byte[] encoded) {
        def body = Base64.getMimeEncoder(64, '\n'.bytes).encodeToString(encoded)
        return "-----BEGIN ${type}-----\n${body}\n-----END ${type}-----"
    }
}
