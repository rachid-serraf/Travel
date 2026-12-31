package com.travel.user

import com.fasterxml.jackson.databind.ObjectMapper
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.source.ImmutableJWKSet
import com.travel.security.config.SecurityProperties
import com.travel.security.model.Role
import com.travel.security.model.Gender
import com.travel.user.client.AuthServiceClient
import com.travel.user.dto.CredentialsResponse
import com.travel.user.model.User
import com.travel.user.repository.UserRepository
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
import org.springframework.web.client.RestClient
import spock.lang.Specification

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.UUID

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest(properties = [
        'spring.datasource.url=jdbc:h2:mem:userdb;DB_CLOSE_DELAY=-1',
        'spring.datasource.driver-class-name=org.h2.Driver',
        'spring.datasource.username=sa',
        'spring.datasource.password=',
        'spring.jpa.hibernate.ddl-auto=create-drop',
        'security.jwt.issuer=travel-auth'
])
@AutoConfigureMockMvc
@Import(UserSecurityIntegrationSpec.TestJwtConfig)
class UserSecurityIntegrationSpec extends Specification {

    private static final UUID ADMIN_ID = UUID.randomUUID()
    private static final UUID MANAGER_ID = UUID.randomUUID()

    @Autowired
    private MockMvc mockMvc

    @Autowired
    private ObjectMapper objectMapper

    @Autowired
    private UserRepository userRepository

    @Autowired
    private JwtEncoder jwtEncoder

    @Autowired
    private StubAuthServiceClient authServiceClient

    def 'no token returns 401'() {
        expect:
        mockMvc.perform(get('/api/users'))
                .andExpect(status().isUnauthorized())
    }

    def 'traveler token returns 403'() {
        expect:
        mockMvc.perform(get('/api/users')
                .header('Authorization', 'Bearer ' + token(UUID.randomUUID(), 'TRAVELER', 900)))
                .andExpect(status().isForbidden())
    }

    def 'manager token returns 403 in phase one'() {
        expect:
        mockMvc.perform(get('/api/users')
                .header('Authorization', 'Bearer ' + token(MANAGER_ID, 'MANAGER', 900)))
                .andExpect(status().isForbidden())
    }

    def 'admin token can access users'() {
        expect:
        mockMvc.perform(get('/api/users')
                .header('Authorization', 'Bearer ' + token(ADMIN_ID, 'ADMIN', 900)))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$').isArray())
    }

    def 'expired token returns 401'() {
        expect:
        mockMvc.perform(get('/api/users')
                .header('Authorization', 'Bearer ' + token(ADMIN_ID, 'ADMIN', -300)))
                .andExpect(status().isUnauthorized())
    }

    def 'altered token returns 401'() {
        given:
        def valid = token(ADMIN_ID, 'ADMIN', 900)
        int index = valid.length().intdiv(2)
        def replacement = valid.charAt(index) == 'A' ? 'B' : 'A'
        def altered = valid.substring(0, index) + replacement + valid.substring(index + 1)

        expect:
        mockMvc.perform(get('/api/users')
                .header('Authorization', 'Bearer ' + altered))
                .andExpect(status().isUnauthorized())
    }

    def 'create user stores profile with id from auth service'() {
        given:
        def id = UUID.randomUUID()
        def adminToken = token(ADMIN_ID, 'ADMIN', 900)
        authServiceClient.nextCredentials =
                new CredentialsResponse(id, 'alice', Role.MANAGER, true)

        when:
        mockMvc.perform(post('/api/users')
                .header('Authorization', 'Bearer ' + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([
                        username: 'alice',
                        password: 'Password123!',
                        name: 'Alice',
                        email: 'alice@example.com',
                        role: 'MANAGER',
                        gender: 'FEMALE',
                        firstName: 'Alice',
                        lastName: 'Example',
                        address: '1 Main Street',
                        phone: '+15550000000'
                ])))
                .andExpect(status().isCreated())
                .andExpect(jsonPath('$.id').value(id.toString()))
                .andExpect(jsonPath('$.email').value('alice@example.com'))

        then:
        userRepository.findById(id).isPresent()
        authServiceClient.createdCredentials == [[
                username: 'alice',
                email: 'alice@example.com',
                password: 'Password123!',
                role: Role.MANAGER,
                gender: Gender.FEMALE,
                authorizationHeader: 'Bearer ' + adminToken
        ]]
    }

    def 'delete user disables credentials before deleting profile'() {
        given:
        def id = UUID.randomUUID()
        userRepository.save(new User(id, 'Bob', 'bob@example.com'))
        def adminToken = token(ADMIN_ID, 'ADMIN', 900)

        when:
        mockMvc.perform(delete('/api/users/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNoContent())

        then:
        authServiceClient.disabledCredentials == [[
                id: id,
                authorizationHeader: 'Bearer ' + adminToken
        ]]
        userRepository.findById(id).isEmpty()
    }

    private String token(UUID subject, String role, long expiresInSeconds) {
        Instant now = Instant.now()
        Instant issuedAt = expiresInSeconds < 0 ? now.plusSeconds(expiresInSeconds - 60) : now
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer('travel-auth')
                .subject(subject.toString())
                .issuedAt(issuedAt)
                .expiresAt(now.plusSeconds(expiresInSeconds))
                .claim('role', role)
                .build()
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId('test').build(), claims))
                .getTokenValue()
    }

    static class StubAuthServiceClient extends AuthServiceClient {
        CredentialsResponse nextCredentials
        List<CredentialsResponse> allCredentials = []
        List<Map<String, Object>> createdCredentials = []
        List<Map<String, Object>> disabledCredentials = []

        StubAuthServiceClient() {
            super(RestClient.builder(), 'http://localhost:8081')
        }

        @Override
        CredentialsResponse createCredentials(String username, String password, Role role, String email,
                Gender gender, String authorizationHeader) {
            createdCredentials << [
                    username: username,
                    email: email,
                    password: password,
                    role: role,
                    gender: gender,
                    authorizationHeader: authorizationHeader
            ]
            return nextCredentials
        }

        @Override
        List<CredentialsResponse> findAllCredentials(String authorizationHeader) {
            return allCredentials
        }

        @Override
        void disableCredentials(UUID id, String authorizationHeader) {
            disabledCredentials << [id: id, authorizationHeader: authorizationHeader]
        }

        @Override
        void deleteCredentials(UUID id, String authorizationHeader) {
        }
    }

    @TestConfiguration
    static class TestJwtConfig {
        @Bean
        @Primary
        StubAuthServiceClient testAuthServiceClient() {
            return new StubAuthServiceClient()
        }

        private static final KeyPair KEYS = generateKeys()

        @Bean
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
