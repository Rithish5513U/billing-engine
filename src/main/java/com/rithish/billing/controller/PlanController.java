package com.rithish.billing.controller;

import com.rithish.billing.dto.PlanRequest;
import com.rithish.billing.dto.PlanResponse;
import com.rithish.billing.entity.Plan;
import com.rithish.billing.exception.ApiException;
import com.rithish.billing.repository.PlanRepository;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/plans")
public class PlanController {

  private final PlanRepository planRepository;

  public PlanController(PlanRepository planRepository) {
    this.planRepository = planRepository;
  }

  @PostMapping
  public ResponseEntity<PlanResponse> createPlan(@Valid @RequestBody PlanRequest request) {
    if (planRepository.existsByCode(request.code())) {
      throw new ApiException("CONFLICT", "plan with code " + request.code() + " already exists");
    }
    Plan plan = new Plan();
    plan.setCode(request.code());
    plan.setName(request.name());
    plan.setPriceCents(request.priceCents());
    plan.setBillingCycle(request.billingCycle());
    plan.setActive(request.active() != null ? request.active() : true);
    Plan saved = planRepository.save(plan);
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(saved));
  }

  @GetMapping
  public ResponseEntity<List<PlanResponse>> listPlans() {
    List<PlanResponse> plans = planRepository.findAll().stream().map(this::toResponse).toList();
    return ResponseEntity.ok(plans);
  }

  @GetMapping("/{id}")
  public ResponseEntity<PlanResponse> getPlan(@PathVariable UUID id) {
    Plan plan = planRepository
        .findById(id)
        .orElseThrow(() -> new ApiException("NOT_FOUND", "plan not found: " + id));
    return ResponseEntity.ok(toResponse(plan));
  }

  private PlanResponse toResponse(Plan plan) {
    return new PlanResponse(
        plan.getId(), plan.getCode(), plan.getName(), plan.getPriceCents(),
        plan.getBillingCycle(), plan.getActive());
  }
}
