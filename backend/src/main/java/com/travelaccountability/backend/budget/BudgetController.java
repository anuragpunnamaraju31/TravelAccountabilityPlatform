package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.budget.BudgetDtos.BudgetSummaryResponse;
import com.travelaccountability.backend.budget.BudgetDtos.CreateItemRequest;
import com.travelaccountability.backend.budget.BudgetDtos.EstimateRequest;
import com.travelaccountability.backend.budget.BudgetDtos.EstimateResponse;
import com.travelaccountability.backend.budget.BudgetDtos.ItemResponse;
import com.travelaccountability.backend.budget.BudgetDtos.UpdateItemRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trips/{tripId}/budget")
public class BudgetController {

	private final BudgetService service;

	public BudgetController(BudgetService service) {
		this.service = service;
	}

	@PostMapping("/estimate")
	public EstimateResponse estimate(@PathVariable long tripId,
			@Valid @RequestBody(required = false) EstimateRequest request) {
		return service.estimate(tripId, request);
	}

	@GetMapping
	public BudgetSummaryResponse summary(@PathVariable long tripId) {
		return service.summary(tripId);
	}

	@PostMapping("/items")
	@ResponseStatus(HttpStatus.CREATED)
	public ItemResponse addItem(@PathVariable long tripId, @Valid @RequestBody CreateItemRequest request) {
		return service.addItem(tripId, request);
	}

	@PatchMapping("/items/{itemId}")
	public ItemResponse updateItem(@PathVariable long tripId, @PathVariable long itemId,
			@Valid @RequestBody UpdateItemRequest request) {
		return service.updateItem(tripId, itemId, request);
	}
}
