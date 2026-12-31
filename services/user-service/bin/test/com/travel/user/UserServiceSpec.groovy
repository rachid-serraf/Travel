package com.travel.user

import com.travel.security.model.Role
import com.travel.user.client.AuthServiceClient
import com.travel.user.dto.CreateUserRequest
import com.travel.user.dto.CredentialsResponse
import com.travel.user.model.User
import com.travel.user.repository.UserRepository
import com.travel.user.service.UserService
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import spock.lang.Specification

class UserServiceSpec extends Specification {

    UserRepository repository = Mock()
    AuthServiceClient authClient = Mock()
    UserService service = new UserService(repository, authClient)

    def setup() {
        authClient.findAllCredentials(_) >> []
        def now = java.time.Instant.now()
        def jwt = new Jwt('token', now, now.plusSeconds(600), [alg: 'none'],
                [sub: UUID.randomUUID().toString()])
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt))
    }

    def cleanup() {
        SecurityContextHolder.clearContext()
    }

    def 'rolls back credentials when profile save fails'() {
        given:
        def id = UUID.randomUUID()
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmailIgnoreCase(request.email()) >> false
        repository.existsByNameIgnoreCase(request.name()) >> false
        authClient.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', 'Bearer token') >>
                new CredentialsResponse(id, 'alice', Role.TRAVELER)
        repository.saveAndFlush(_ as User) >> { throw new RuntimeException('db down') }

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.INTERNAL_SERVER_ERROR.value()
        1 * authClient.deleteCredentials(id, 'Bearer token')
    }

    def 'findById throws 404 when user does not exist'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.empty()

        when:
        service.findById(id)

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.NOT_FOUND.value()
        ex.reason == 'User not found'
    }

    def 'create rejects duplicate email before calling auth service'() {
        given:
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmailIgnoreCase(request.email()) >> true

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.CONFLICT.value()
        ex.reason == 'Email already exists'
        0 * authClient.createCredentials(_, _, _, _, _)
    }

    def 'create maps auth service conflict to 409'() {
        given:
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmailIgnoreCase(request.email()) >> false
        repository.existsByNameIgnoreCase(request.name()) >> false
        authClient.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', 'Bearer token') >> {
            throw new IllegalStateException('Username already exists')
        }

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.CONFLICT.value()
        ex.reason == 'Username already exists'
    }

    def 'deletes credentials before deleting profile'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(id, 'Bob', 'bob@example.com'))

        when:
        service.delete(id, 'Bearer token')

        then:
        1 * authClient.deleteCredentials(id, 'Bearer token')

        then:
        1 * repository.deleteById(id)
    }

    def 'does not delete profile when deleting credentials fails'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(id, 'Bob', 'bob@example.com'))
        authClient.deleteCredentials(id, 'Bearer token') >> {
            throw new IllegalStateException('auth down')
        }

        when:
        service.delete(id, 'Bearer token')

        then:
        thrown(IllegalStateException)
        0 * repository.deleteById(_)
    }
}
