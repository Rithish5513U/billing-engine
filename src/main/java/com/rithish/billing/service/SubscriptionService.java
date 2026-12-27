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
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SubscriptionService {

  private final SubscriptionRepository subscriptionRepository;
  private final InvoiceRepository invoiceRepository;
  private final CustomerRepository customerRepository;
  private final PlanRepository planRepository;

  @Transactional
  public SubscriptionResponse createSubscription(UUID customerId, UUID planId, UUID callerCustomerId) {
    if (callerCustomerId != null && !callerCustomerId.equals(customerId)) {
      throw new ApiException("FORBIDDEN", "customer does not own this subscription");
    }
    if (!customerRepository.existsById(customerId)) {
      throw new ApiException("NOT_FOUND", "customer not found: " + customerId);
    }

    Plan plan = planRepository.findById(planId)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "plan not found: " + planId));

    LocalDateTime now = LocalDateTime.now();
    LocalDateTime periodEnd = plan.getBillingCycle() == Plan.BillingCycle.YEARLY
        ? now.plus(1, ChronoUnit.YEARS)
        : now.plus(1, ChronoUnit.MONTHS);

    Subscription subscription = new Subscription();
    subscription.setCustomerId(customerId);
    subscription.setPlanId(planId);
    subscription.setStatus(Subscription.Status.ACTIVE);
    subscription.setCurrentPeriodStart(now);
    subscription.setCurrentPeriodEnd(periodEnd);
    Subscription savedSubscription = subscriptionRepository.save(subscription);

    Invoice invoice = new Invoice();
    invoice.setSubscriptionId(savedSubscription.getId());
    invoice.setCustomerId(customerId);
    invoice.setAmountCents(plan.getPriceCents());
    invoice.setStatus(Invoice.Status.OPEN);
    invoice.setDueDate(now.plus(7, ChronoUnit.DAYS));
    invoiceRepository.save(invoice);

    return toResponse(savedSubscription);
  }

  @Transactional
  public SubscriptionResponse upgradeSubscription(UUID subscriptionId, UUID newPlanId, UUID callerCustomerId) {
    Subscription subscription = subscriptionRepository.findById(subscriptionId)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "subscription not found: " + subscriptionId));

    if (callerCustomerId != null && !callerCustomerId.equals(subscription.getCustomerId())) {
      throw new ApiException("FORBIDDEN", "customer does not own this subscription");
    }

    Plan newPlan = planRepository.findById(newPlanId)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "plan not found: " + newPlanId));

    subscription.setPlanId(newPlanId);
    Subscription saved = subscriptionRepository.save(subscription);
    return toResponse(saved);
  }

  @Transactional
  public SubscriptionResponse cancelSubscription(UUID subscriptionId, UUID callerCustomerId) {
    Subscription subscription = subscriptionRepository.findById(subscriptionId)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "subscription not found: " + subscriptionId));

    if (callerCustomerId != null && !callerCustomerId.equals(subscription.getCustomerId())) {
      throw new ApiException("FORBIDDEN", "customer does not own this subscription");
    }

    subscription.setStatus(Subscription.Status.CANCELED);
    Subscription saved = subscriptionRepository.save(subscription);
    return toResponse(saved);
  }

  private SubscriptionResponse toResponse(Subscription subscription) {
    return new SubscriptionResponse(
        subscription.getId(),
        subscription.getCustomerId(),
        subscription.getPlanId(),
        subscription.getStatus(),
        subscription.getCurrentPeriodStart(),
        subscription.getCurrentPeriodEnd(),
        subscription.getVersion());
  }
}