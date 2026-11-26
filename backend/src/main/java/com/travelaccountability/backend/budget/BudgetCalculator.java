package com.travelaccountability.backend.budget;

/** Strategy for estimating a trip budget. Implementations must be deterministic and side-effect free. */
public interface BudgetCalculator {

	BudgetEstimate calculate(BudgetRequest request);
}
