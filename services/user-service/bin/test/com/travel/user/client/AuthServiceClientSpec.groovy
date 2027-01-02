package com.travel.user.client

import com.travel.security.model.Role
import com.travel.user.dto.response.CredentialsResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.web.client.RestClient
import spock.lang.Specification

import java.util.UUID

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus

class AuthServiceClientSpec extends Specification {

    RestClient.Builder builder = RestClient.builder()
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build()
    AuthServiceClient client = new AuthServiceClient(builder, 'http://auth-service:8081')

    def 'create credentials defaults missing email and gender'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo('http://auth-service:8081/api/internal/credentials'))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath('$.username').value('alice'))
                .andExpect(jsonPath('$.role').value('TRAVELER'))
                .andExpect(jsonPath('$.email').doesNotExist())
                .andExpect(jsonPath('$.gender').value('FEMALE'))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                        {
                          "id": "${id}",
                          "username": "alice",
                          "role": "TRAVELER",
                          "enabled": true
                        }
                        """))

        when:
        CredentialsResponse response = client.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'Bearer admin-token')

        then:
        response.id() == id

        cleanup:
        server.verify()
    }

    def 'create credentials defaults gender when email is provided'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo('http://auth-service:8081/api/internal/credentials'))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath('$.email').value('alice@example.com'))
                .andExpect(jsonPath('$.gender').value('FEMALE'))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                        {
                          "id": "${id}",
                          "username": "alice",
                          "role": "TRAVELER",
                          "enabled": true
                        }
                        """))

        when:
        CredentialsResponse response = client.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', 'Bearer admin-token')

        then:
        response.id() == id

        cleanup:
        server.verify()
    }

    def 'create credentials posts request and parses response'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo('http://auth-service:8081/api/internal/credentials'))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, 'Bearer admin-token'))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath('$.username').value('alice'))
                .andExpect(jsonPath('$.password').value('Password123!'))
                .andExpect(jsonPath('$.role').value('TRAVELER'))
                .andExpect(jsonPath('$.email').value('alice@example.com'))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                        {
                          "id": "${id}",
                          "username": "alice",
                          "role": "TRAVELER",
                          "enabled": true
                        }
                        """))

        when:
        CredentialsResponse response = client.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', 'Bearer admin-token')

        then:
        response.id() == id
        response.username() == 'alice'
        response.role() == Role.TRAVELER
        response.enabled()

        cleanup:
        server.verify()
    }

    def 'create credentials maps 409 to username conflict'() {
        given:
        server.expect(requestTo('http://auth-service:8081/api/internal/credentials'))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CONFLICT))

        when:
        client.createCredentials('alice', 'Password123!', Role.TRAVELER, 'Bearer admin-token')

        then:
        def ex = thrown(IllegalStateException)
        ex.message == 'Username already exists'

        cleanup:
        server.verify()
    }

    def 'create credentials maps other error status to generic failure'() {
        given:
        server.expect(requestTo('http://auth-service:8081/api/internal/credentials'))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR))

        when:
        client.createCredentials('alice', 'Password123!', Role.TRAVELER, 'Bearer admin-token')

        then:
        def ex = thrown(IllegalStateException)
        ex.message == 'Auth service request failed with status 500'
        ex.cause != null

        cleanup:
        server.verify()
    }

    def 'disable credentials deletes credential endpoint with auth header'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo("http://auth-service:8081/api/internal/credentials/${id}"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header(HttpHeaders.AUTHORIZATION, 'Bearer admin-token'))
                .andRespond(withStatus(HttpStatus.NO_CONTENT))

        when:
        client.disableCredentials(id, 'Bearer admin-token')

        then:
        noExceptionThrown()

        cleanup:
        server.verify()
    }

    def 'disable credentials maps errors'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo("http://auth-service:8081/api/internal/credentials/${id}"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE))

        when:
        client.disableCredentials(id, 'Bearer admin-token')

        then:
        def ex = thrown(IllegalStateException)
        ex.message == 'Auth service request failed with status 503'

        cleanup:
        server.verify()
    }

    def 'delete credentials deletes permanent credential endpoint'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo("http://auth-service:8081/api/internal/credentials/${id}/permanent"))
                .andExpect(method(HttpMethod.DELETE))
                .andExpect(header(HttpHeaders.AUTHORIZATION, 'Bearer admin-token'))
                .andRespond(withStatus(HttpStatus.NO_CONTENT))

        when:
        client.deleteCredentials(id, 'Bearer admin-token')

        then:
        noExceptionThrown()

        cleanup:
        server.verify()
    }

    def 'delete credentials maps errors'() {
        given:
        def id = UUID.randomUUID()
        server.expect(requestTo("http://auth-service:8081/api/internal/credentials/${id}/permanent"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withStatus(HttpStatus.NOT_FOUND))

        when:
        client.deleteCredentials(id, 'Bearer admin-token')

        then:
        def ex = thrown(IllegalStateException)
        ex.message == 'Auth service request failed with status 404'

        cleanup:
        server.verify()
    }
}
