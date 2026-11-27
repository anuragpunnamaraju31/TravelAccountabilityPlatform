package com.travelaccountability.backend.budget;

import com.travelaccountability.backend.budget.BudgetDtos.EstimateResponse;
import com.travelaccountability.backend.budget.BudgetDtos.PreviewRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated, stateless budget preview used before a trip exists (trip wizard). */
@RestController
@RequestMapping("/api/v1/budget")
public class BudgetPreviewController {

	private final BudgetService service;

	public BudgetPreviewController(BudgetService service) {
		this.service = service;
	}

	@PostMapping("/preview")
	public EstimateResponse preview(@Valid @RequestBody PreviewRequest request) {
		return service.preview(request);
	}
}
