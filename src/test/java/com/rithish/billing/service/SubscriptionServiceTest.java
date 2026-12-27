package com.rithish.billing.service;

import com.rithish.billing.dto.SubscriptionResponse;
import com.rithish.billing.entity.Invoice;
import com.rithish.billing.entity.Plan;
import com.rithish.billing.entity.Subscription;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.CustomerRepository;
import com.rithish.billing.repository.InvoiceRepository;
import com.rithish.billing.repository.PlanRepository;
import com.rithish.billing.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

  @Mock
  private SubscriptionRepository subscriptionRepository;

  @Mock
  private InvoiceRepository invoiceRepository;

  @Mock
  private CustomerRepository customerRepository;

  @Mock
  private PlanRepository planRepository;

  @InjectMocks
  private SubscriptionService subscriptionService;

  private UUID customerId;
  private UUID planId;
  private UUID callerCustomerId;

  @BeforeEach
  void setUp() {
    customerId = UUID.randomUUID();
    planId = UUID.randomUUID();
    callerCustomerId = customerId;
  }

  @Test
  void shouldCreateSubscriptionWithMonthlyPeriod() {
    Plan plan = new Plan();
    plan.setId(planId);
    plan.setCode("monthly");
    plan.setName("Monthly");
    plan.setPriceCents(999L);
    plan.setBillingCycle(Plan.BillingCycle.MONTHLY);
    plan.setActive(true);

    lenient().when(customerRepository.existsById(customerId)).thenReturn(true);
    lenient().when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
    lenient().when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));
    lenient().when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));

    SubscriptionResponse response = subscriptionService.createSubscription(customerId, planId, callerCustomerId);

    assertThat(response.customerId()).isEqualTo(customerId);
    assertThat(response.planId()).isEqualTo(planId);
    assertThat(response.status()).isEqualTo(Subscription.Status.ACTIVE);
    assertThat(response.currentPeriodEnd()).isAfter(response.currentPeriodStart());
    assertThat(response.currentPeriodEnd()).isBefore(response.currentPeriodStart().plusDays(33));
  }

  @Test
  void shouldCreateSubscriptionWithYearlyPeriod() {
    Plan plan = new Plan();
    plan.setId(planId);
    plan.setCode("yearly");
    plan.setName("Yearly");
    plan.setPriceCents(9999L);
    plan.setBillingCycle(Plan.BillingCycle.YEARLY);
    plan.setActive(true);

    lenient().when(customerRepository.existsById(customerId)).thenReturn(true);
    lenient().when(planRepository.findById(planId)).thenReturn(Optional.of(plan));
    lenient().when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> inv.getArgument(0));
    lenient().when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> inv.getArgument(0));

    SubscriptionResponse response = subscriptionService.createSubscription(customerId, planId, callerCustomerId);

    assertThat(response.currentPeriodEnd()).isAfter(response.currentPeriodStart().plusDays(360));
  }

  @Test
  void shouldThrowForbiddenWhenCallerDoesNotOwnSubscription() {
    UUID otherCallerId = UUID.randomUUID();

    lenient().when(customerRepository.existsById(customerId)).thenReturn(true);
    lenient().when(planRepository.findById(planId)).thenReturn(Optional.of(new Plan()));

    assertThatThrownBy(() -> subscriptionService.createSubscription(customerId, planId, otherCallerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("FORBIDDEN"));
  }

  @Test
  void shouldThrowForbiddenOnUpgradeWhenCallerDoesNotOwn() {
    UUID subscriptionId = UUID.randomUUID();
    UUID otherCallerId = UUID.randomUUID();

    Subscription subscription = new Subscription();
    subscription.setId(subscriptionId);
    subscription.setCustomerId(customerId);
    subscription.setStatus(Subscription.Status.ACTIVE);

    lenient().when(subscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

    assertThatThrownBy(() -> subscriptionService.upgradeSubscription(subscriptionId, planId, otherCallerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("FORBIDDEN"));
  }

  @Test
  void shouldThrowForbiddenOnCancelWhenCallerDoesNotOwn() {
    UUID subscriptionId = UUID.randomUUID();
    UUID otherCallerId = UUID.randomUUID();

    Subscription subscription = new Subscription();
    subscription.setId(subscriptionId);
    subscription.setCustomerId(customerId);
    subscription.setStatus(Subscription.Status.ACTIVE);

    lenient().when(subscriptionRepository.findById(subscriptionId)).thenReturn(Optional.of(subscription));

    assertThatThrownBy(() -> subscriptionService.cancelSubscription(subscriptionId, otherCallerId))
        .isInstanceOf(ApiException.class)
        .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("FORBIDDEN"));
  }
}