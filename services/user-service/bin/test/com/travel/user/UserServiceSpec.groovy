package com.travel.user

import com.travel.security.model.Role
import com.travel.security.model.Gender
import com.travel.user.client.AuthServiceClient
import com.travel.user.dto.request.CreateUserRequest
import com.travel.user.dto.response.CredentialsResponse
import com.travel.user.model.User
import com.travel.user.repository.UserRepository
import com.travel.user.service.UserService
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

class UserServiceSpec extends Specification {

    UserRepository repository = Mock()
    AuthServiceClient authClient = Mock()
    UserService service = new UserService(repository, authClient)

    def 'rolls back credentials when profile save fails'() {
        given:
        def id = UUID.randomUUID()
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmail(request.email()) >> false
        authClient.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', Gender.FEMALE, 'Bearer token') >>
                new CredentialsResponse(id, 'alice', Role.TRAVELER, true)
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
        repository.existsByEmail(request.email()) >> true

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
        repository.existsByEmail(request.email()) >> false
        authClient.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', Gender.FEMALE, 'Bearer token') >> {
            throw new IllegalStateException('Username already exists')
        }

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.CONFLICT.value()
        ex.reason == 'Username already exists'
    }

    def 'disables credentials before deleting profile'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(id, 'Bob', 'bob@example.com'))

        when:
        service.delete(id, 'Bearer token')

        then:
        1 * authClient.disableCredentials(id, 'Bearer token')

        then:
        1 * repository.deleteById(id)
    }

    def 'does not delete profile when disabling credentials fails'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(id, 'Bob', 'bob@example.com'))
        authClient.disableCredentials(id, 'Bearer token') >> {
            throw new IllegalStateException('auth down')
        }

        when:
        service.delete(id, 'Bearer token')

        then:
        thrown(IllegalStateException)
        0 * repository.deleteById(_)
    }
}
