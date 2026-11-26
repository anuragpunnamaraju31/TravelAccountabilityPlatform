package com.travelaccountability.backend.accountability;

/** Extension point for recovery strategies. Implementations must be deterministic and side-effect free. */
public interface RecoveryPlanner {

	RecoveryPlan plan(ReadinessInput input);
}
