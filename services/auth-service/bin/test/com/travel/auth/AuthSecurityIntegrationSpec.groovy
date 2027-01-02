package com.travel.auth

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.travel.auth.model.AuthUser
import com.travel.auth.repository.AuthUserRepository
import com.travel.auth.security.JwtKeyProvider
import com.travel.security.model.Role
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet as EncoderClaims
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import spock.lang.Specification

import java.time.Instant
import java.util.UUID

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@SpringBootTest(properties = [
        'spring.datasource.url=jdbc:h2:mem:authdb;DB_CLOSE_DELAY=-1',
        'spring.datasource.driver-class-name=org.h2.Driver',
        'spring.datasource.username=sa',
        'spring.datasource.password=',
        'spring.jpa.hibernate.ddl-auto=create-drop',
        'security.first-admin.username=admin',
        'security.first-admin.password=AdminPass123!',
        'security.first-admin.email=admin@example.com',
        'security.jwt.issuer=travel-auth'
])
@AutoConfigureMockMvc
class AuthSecurityIntegrationSpec extends Specification {

    @Autowired
    private MockMvc mockMvc

    @Autowired
    private ObjectMapper objectMapper

    @Autowired
    private AuthUserRepository userRepository

    @Autowired
    private PasswordEncoder passwordEncoder

    @Autowired
    private JwtEncoder jwtEncoder

    @Autowired
    private JwtKeyProvider jwtKeyProvider

    def 'first admin is created with bcrypt password'() {
        when:
        def admin = userRepository.findByUsername('admin').orElseThrow()

        then:
        admin.getRole() == Role.ADMIN
        admin.getEmail() == 'admin@example.com'
        admin.isEnabled()
        admin.getPasswordHash().startsWith('$2')
        passwordEncoder.matches('AdminPass123!', admin.getPasswordHash())
    }

    def 'login returns rs256 access token with expected claims and refresh token'() {
        when:
        def response = login('admin', 'AdminPass123!')
        def accessToken = response.get('accessToken').asText()
        def parsed = SignedJWT.parse(accessToken)
        def claims = parsed.getJWTClaimsSet()
        def admin = userRepository.findByUsername('admin').orElseThrow()

        then:
        response.get('refreshToken').asText() != null
        response.get('tokenType').asText() == 'Bearer'
        response.get('expiresIn').asLong() == 900
        parsed.getHeader().getAlgorithm() == JWSAlgorithm.RS256
        claims.getSubject() == admin.getId().toString()
        claims.getStringClaim('role') == 'ADMIN'
        claims.getStringClaim('email') == 'admin@example.com'
        claims.getIssuer() == 'travel-auth'
        claims.getExpirationTime().toInstant().getEpochSecond() -
                claims.getIssueTime().toInstant().getEpochSecond() == 900
    }

    def 'login accepts email and returns gender and email claims'() {
        given:
        def adminToken = login('admin', 'AdminPass123!').get('accessToken').asText()
        def email = "traveler-${UUID.randomUUID()}@example.com".toString()
        def username = 'traveler-' + UUID.randomUUID()
        mockMvc.perform(post('/api/internal/credentials')
                .header('Authorization', 'Bearer ' + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([
                        username: username,
                        email: email,
                        password: 'Password123!',
                        role: 'TRAVELER',
                        gender: 'MALE'
                ])))
                .andExpect(status().isCreated())

        when:
        def response = login(email, 'Password123!')
        def claims = SignedJWT.parse(response.get('accessToken').asText()).getJWTClaimsSet()

        then:
        response.get('email').asText() == email
        response.get('gender').asText() == 'MALE'
        claims.getStringClaim('email') == email
        claims.getStringClaim('gender') == 'MALE'
    }

    def 'wrong password returns 401'() {
        expect:
        mockMvc.perform(post('/api/auth/login')
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson('admin', 'wrong-password')))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath('$.error').value('invalid_credentials'))
    }

    def 'refresh rotates token and logout revokes it'() {
        given:
        def login = login('admin', 'AdminPass123!')
        def firstRefresh = login.get('refreshToken').asText()
        def refreshResult = mockMvc.perform(post('/api/auth/refresh')
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([refreshToken: firstRefresh])))
                .andExpect(status().isOk())
                .andReturn()
        def refreshed = objectMapper.readTree(refreshResult.getResponse().getContentAsString())
        def secondRefresh = refreshed.get('refreshToken').asText()

        when:
        mockMvc.perform(post('/api/auth/refresh')
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([refreshToken: firstRefresh])))
                .andExpect(status().isUnauthorized())

        and:
        mockMvc.perform(post('/api/auth/logout')
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([refreshToken: secondRefresh])))
                .andExpect(status().isNoContent())

        and:
        mockMvc.perform(post('/api/auth/refresh')
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([refreshToken: secondRefresh])))
                .andExpect(status().isUnauthorized())

        then:
        noExceptionThrown()
    }

    def 'jwks is public and exposes only public key'() {
        expect:
        mockMvc.perform(get('/.well-known/jwks.json'))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.keys[0].kty').value('RSA'))
                .andExpect(jsonPath('$.keys[0].alg').value('RS256'))
                .andExpect(jsonPath('$.keys[0].kid').isNotEmpty())
                .andExpect(jsonPath('$.keys[0].n').isNotEmpty())
                .andExpect(jsonPath('$.keys[0].e').isNotEmpty())
                .andExpect(jsonPath('$.keys[0].d').doesNotExist())
    }

    def 'protected endpoint without token returns 401'() {
        expect:
        mockMvc.perform(post('/api/internal/credentials')
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentialJson('no-token-user', 'Password123!')))
                .andExpect(status().isUnauthorized())
    }

    def 'traveler token returns 403 on admin endpoint'() {
        given:
        def adminToken = login('admin', 'AdminPass123!').get('accessToken').asText()
        def username = 'traveler-' + UUID.randomUUID()
        createCredential(adminToken, username, 'Password123!', 'TRAVELER')
        def travelerToken = login(username, 'Password123!').get('accessToken').asText()

        expect:
        mockMvc.perform(post('/api/internal/credentials')
                .header('Authorization', 'Bearer ' + travelerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentialJson('blocked-' + UUID.randomUUID(), 'Password123!')))
                .andExpect(status().isForbidden())
    }

    def 'admin creates disables and deletes credentials'() {
        given:
        def adminToken = login('admin', 'AdminPass123!').get('accessToken').asText()
        def username = 'managed-' + UUID.randomUUID()
        def created = createCredential(adminToken, username, 'Password123!', 'TRAVELER')
        def id = UUID.fromString(created.get('id').asText())
        def travelerLogin = login(username, 'Password123!')
        def refreshToken = travelerLogin.get('refreshToken').asText()

        when:
        mockMvc.perform(delete('/api/internal/credentials/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNoContent())

        then:
        created.get('username').asText() == username

        when:
        mockMvc.perform(post('/api/auth/login')
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(username, 'Password123!')))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath('$.error').value('account_disabled'))

        then:
        noExceptionThrown()

        when:
        mockMvc.perform(post('/api/auth/refresh')
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([refreshToken: refreshToken])))
                .andExpect(status().isUnauthorized())

        and:
        mockMvc.perform(delete('/api/internal/credentials/{id}/permanent', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNoContent())

        then:
        userRepository.findById(id).isEmpty()
    }

    def 'expired token returns 401'() {
        given:
        def admin = userRepository.findByUsername('admin').orElseThrow()
        def now = Instant.now()
        def claims = EncoderClaims.builder()
                .issuer('travel-auth')
                .subject(admin.getId().toString())
                .issuedAt(now.minusSeconds(1000))
                .expiresAt(now.minusSeconds(300))
                .claim('role', 'ADMIN')
                .build()
        def expired = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId(jwtKeyProvider.getKeyId()).build(),
                claims)).getTokenValue()

        expect:
        mockMvc.perform(post('/api/internal/credentials')
                .header('Authorization', 'Bearer ' + expired)
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentialJson('expired-' + UUID.randomUUID(), 'Password123!')))
                .andExpect(status().isUnauthorized())
    }

    def 'altered token returns 401'() {
        given:
        def adminToken = login('admin', 'AdminPass123!').get('accessToken').asText()
        int index = adminToken.length().intdiv(2)
        def replacement = adminToken.charAt(index) == 'A' ? 'B' : 'A'
        def altered = adminToken.substring(0, index) + replacement + adminToken.substring(index + 1)

        expect:
        mockMvc.perform(post('/api/internal/credentials')
                .header('Authorization', 'Bearer ' + altered)
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentialJson('altered-' + UUID.randomUUID(), 'Password123!')))
                .andExpect(status().isUnauthorized())
    }

    def 'duplicate username returns 409'() {
        given:
        def adminToken = login('admin', 'AdminPass123!').get('accessToken').asText()
        def username = 'duplicate-' + UUID.randomUUID()
        createCredential(adminToken, username, 'Password123!', 'TRAVELER')

        expect:
        mockMvc.perform(post('/api/internal/credentials')
                .header('Authorization', 'Bearer ' + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentialJson(username, 'Password123!')))
                .andExpect(status().isConflict())
                .andExpect(jsonPath('$.error').value('username_exists'))
    }

    def 'unknown credential id returns 404 for disable and permanent delete'() {
        given:
        def adminToken = login('admin', 'AdminPass123!').get('accessToken').asText()
        def id = UUID.randomUUID()

        expect:
        mockMvc.perform(delete('/api/internal/credentials/{id}', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath('$.error').value('not_found'))

        and:
        mockMvc.perform(delete('/api/internal/credentials/{id}/permanent', id)
                .header('Authorization', 'Bearer ' + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath('$.error').value('not_found'))
    }

    private JsonNode login(String username, String password) {
        MvcResult result = mockMvc.perform(post('/api/auth/login')
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(username, password)))
                .andExpect(status().isOk())
                .andReturn()
        return objectMapper.readTree(result.getResponse().getContentAsString())
    }

    private JsonNode createCredential(String adminToken, String username, String password, String role) {
        MvcResult result = mockMvc.perform(post('/api/internal/credentials')
                .header('Authorization', 'Bearer ' + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString([
                        username: username, password: password, role: role, gender: 'FEMALE'
                ])))
                .andExpect(status().isCreated())
                .andReturn()
        return objectMapper.readTree(result.getResponse().getContentAsString())
    }

    private String loginJson(String username, String password) {
        return objectMapper.writeValueAsString([username: username, password: password])
    }

    private String credentialJson(String username, String password) {
        return objectMapper.writeValueAsString([
                username: username, password: password, role: 'TRAVELER', gender: 'FEMALE'
        ])
    }
}
