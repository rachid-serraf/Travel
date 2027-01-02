package com.travel.payment

import com.fasterxml.jackson.databind.ObjectMapper
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.travel.security.config.SecurityProperties
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.test.web.servlet.MockMvc
import spock.lang.Specification

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.UUID

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest(properties = [
        'spring.datasource.url=jdbc:h2:mem:paymentdb;DB_CLOSE_DELAY=-1',
        'spring.datasource.driver-class-name=org.h2.Driver',
        'spring.datasource.username=sa',
        'spring.datasource.password=',
        'spring.jpa.hibernate.ddl-auto=create-drop',
        'security.jwt.issuer=travel-auth'
])
@AutoConfigureMockMvc
@Import(PaymentSecurityIntegrationSpec.TestJwtConfig)
class PaymentSecurityIntegrationSpec extends Specification {

    private static final UUID ADMIN_ID = UUID.randomUUID()

    @Autowired
    private MockMvc mockMvc

    @Autowired
    private ObjectMapper objectMapper

    @Autowired
    private JwtEncoder jwtEncoder

    def 'no token returns 401'() {
        expect:
        mockMvc.perform(get('/api/payments/methods').param('userId', UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized())
    }

    def 'traveler token returns 403'() {
        expect:
        mockMvc.perform(get('/api/payments/methods')
                .param('userId', UUID.randomUUID().toString())
                .header('Authorization', 'Bearer ' + token(UUID.randomUUID(), 'TRAVELER', 900)))
                .andExpect(status().isForbidden())
    }

    def 'manager token returns 403'() {
        expect:
        mockMvc.perform(get('/api/payments/methods')
                .param('userId', UUID.randomUUID().toString())
                .header('Authorization', 'Bearer ' + token(UUID.randomUUID(), 'MANAGER', 900)))
                .andExpect(status().isForbidden())
    }

    def 'admin can run the payment method crud lifecycle'() {
        given:
        def adminToken = token(ADMIN_ID, 'ADMIN', 900)
        def userId = UUID.randomUUID()

        when:
        def created = mockMvc.perform(post('/api/payments/methods')
                .header('Authorization', 'Bearer ' + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([
                        userId: userId,
                        provider: 'STRIPE',
                        providerMethodId: 'pm_123',
                        label: 'Travel Card',
                        default: true
                ])))
                .andExpect(status().isCreated())
                .andExpect(jsonPath('$.userId').value(userId.toString()))
                .andExpect(jsonPath('$.provider').value('STRIPE'))
                .andExpect(jsonPath('$.providerMethodId').value('pm_123'))
                .andExpect(jsonPath('$.label').value('Travel Card'))
                .andExpect(jsonPath('$.default').value(true))
                .andReturn().response.contentAsString
        def id = objectMapper.readTree(created).get('id').asText()

        then:
        mockMvc.perform(get('/api/payments/methods').param('userId', userId.toString())
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$[0].id').value(id))

        and:
        mockMvc.perform(get('/api/payments/methods/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.providerMethodId').value('pm_123'))

        and:
        mockMvc.perform(patch('/api/payments/methods/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([label: 'Updated Card', default: true])))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.label').value('Updated Card'))
                .andExpect(jsonPath('$.default').value(true))

        and:
        mockMvc.perform(delete('/api/payments/methods/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNoContent())

        and:
        mockMvc.perform(get('/api/payments/methods/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNotFound())
    }

    private String token(UUID subject, String role, long expiresInSeconds) {
        Instant now = Instant.now()
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer('travel-auth')
                .subject(subject.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(expiresInSeconds))
                .claim('role', role)
                .build()
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId('test').build(), claims))
                .getTokenValue()
    }

    @TestConfiguration
    static class TestJwtConfig {
        private static final KeyPair KEYS = generateKeys()

        @Bean
        @Primary
        JwtDecoder jwtDecoder(SecurityProperties properties) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey((RSAPublicKey) KEYS.getPublic())
                    .build()
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.getJwt().getIssuer()))
            return decoder
        }

        @Bean
        JwtEncoder jwtEncoder() {
            RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) KEYS.getPublic())
                    .privateKey((RSAPrivateKey) KEYS.getPrivate())
                    .keyID('test')
                    .build()
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsaKey)))
        }

        private static KeyPair generateKeys() {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance('RSA')
                generator.initialize(2048)
                return generator.generateKeyPair()
            } catch (Exception ex) {
                throw new IllegalStateException(ex)
            }
        }
    }
}
