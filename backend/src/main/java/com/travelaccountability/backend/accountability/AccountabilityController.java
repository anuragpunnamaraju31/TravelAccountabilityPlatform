package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.AccountabilityDtos.ApplyRecoveryRequest;
import com.travelaccountability.backend.accountability.AccountabilityDtos.ApplyRecoveryResponse;
import com.travelaccountability.backend.accountability.AccountabilityDtos.ReadinessResponse;
import com.travelaccountability.backend.accountability.AccountabilityDtos.RecoveryResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/accountability")
public class AccountabilityController {

	private final AccountabilityService service;

	public AccountabilityController(AccountabilityService service) {
		this.service = service;
	}

	@GetMapping("/readiness")
	public ReadinessResponse readiness(@PathVariable long tripId) {
		return service.readiness(tripId);
	}

	@GetMapping("/recovery")
	public RecoveryResponse recovery(@PathVariable long tripId) {
		return service.recovery(tripId);
	}

	@PostMapping("/recovery/apply")
	public ApplyRecoveryResponse apply(@PathVariable long tripId, @Valid @RequestBody ApplyRecoveryRequest request) {
		return service.apply(tripId, request);
	}
}
