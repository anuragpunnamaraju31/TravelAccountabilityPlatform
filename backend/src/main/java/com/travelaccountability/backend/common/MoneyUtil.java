package com.travelaccountability.backend.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers. All money is BigDecimal with scale 2 and HALF_UP rounding; never floating point. */
public final class MoneyUtil {

	public static final int SCALE = 2;
	public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE);

	private MoneyUtil() {
	}

	public static BigDecimal round(BigDecimal value) {
		return value.setScale(SCALE, RoundingMode.HALF_UP);
	}

	public static BigDecimal max(BigDecimal a, BigDecimal b) {
		return a.compareTo(b) >= 0 ? a : b;
	}

	public static BigDecimal min(BigDecimal a, BigDecimal b) {
		return a.compareTo(b) <= 0 ? a : b;
	}
}
