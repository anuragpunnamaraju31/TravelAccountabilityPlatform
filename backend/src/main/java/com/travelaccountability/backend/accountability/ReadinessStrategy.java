package com.travelaccountability.backend.accountability;

/**
 * Extension point for readiness algorithms. DTRR is one implementation; the evaluation baselines
 * (checklist, deadline-only) are others, so they can be compared on identical input.
 * Implementations must be deterministic and side-effect free.
 */
public interface ReadinessStrategy {

	String name();

	ReadinessReport assess(ReadinessInput input);
}
