package com.travel.payment.service

import com.travel.payment.dto.SavePaymentMethodRequest
import com.travel.payment.dto.UpdatePaymentMethodRequest
import com.travel.payment.model.PaymentMethod
import com.travel.payment.model.Provider
import com.travel.payment.repository.PaymentMethodRepository
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

class PaymentMethodServiceSpec extends Specification {

    PaymentMethodRepository repository = Mock()
    PaymentMethodService service = new PaymentMethodService(repository)

    UUID userId = UUID.randomUUID()

    def 'create saves a method and clears previous defaults when requested'() {
        given:
        def existing = new PaymentMethod(userId, Provider.STRIPE, 'pm_old', 'Old')
        setId(existing, UUID.randomUUID())
        existing.setDefault(true)
        def request = new SavePaymentMethodRequest(userId, Provider.PAYPAL, 'token_1', '  Wallet  ', true)
        repository.findByUserIdAndDefaultMethodTrue(userId) >> [existing]
        repository.save(_ as PaymentMethod) >> { PaymentMethod method -> method }

        when:
        def response = service.create(request)

        then:
        !existing.isDefault()
        1 * repository.save(existing)
        1 * repository.save({ PaymentMethod method ->
            method.userId == userId &&
                    method.provider == Provider.PAYPAL &&
                    method.providerMethodId == 'token_1' &&
                    method.label == 'Wallet' &&
                    method.isDefault()
        }) >> { PaymentMethod method -> method }
        response.label == 'Wallet'
        response.providerMethodId == 'token_1'
    }

    def 'update changes label and default without clearing the updated method'() {
        given:
        def id = UUID.randomUUID()
        def method = new PaymentMethod(userId, Provider.STRIPE, 'pm_1', 'Card')
        setId(method, id)
        def other = new PaymentMethod(userId, Provider.PAYPAL, 'ba_1', 'Wallet')
        setId(other, UUID.randomUUID())
        other.setDefault(true)
        repository.findById(id) >> Optional.of(method)
        repository.findByUserIdAndDefaultMethodTrue(userId) >> [other, method]
        repository.save(_ as PaymentMethod) >> { PaymentMethod value -> value }

        when:
        def response = service.update(id, new UpdatePaymentMethodRequest('Travel Card', true))

        then:
        response.label == 'Travel Card'
        response.defaultMethod
        method.isDefault()
        !other.isDefault()
        1 * repository.save(other) >> other
        1 * repository.save(method) >> method
    }

    def 'findById throws not found'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.empty()

        when:
        service.findById(id)

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.NOT_FOUND.value()
    }

    def 'delete removes the method from the database'() {
        given:
        def id = UUID.randomUUID()
        def method = new PaymentMethod(userId, Provider.STRIPE, 'pm_1', 'Card')
        repository.findById(id) >> Optional.of(method)

        when:
        service.delete(id)

        then:
        1 * repository.delete(method)
    }

    private void setId(PaymentMethod method, UUID id) {
        def field = PaymentMethod.getDeclaredField('id')
        field.accessible = true
        field.set(method, id)
    }
}
