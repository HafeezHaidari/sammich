package sammich.meal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.TemporalAccessor;
import java.util.List;

import sammich.common.DayCalendar;
import sammich.common.InvalidField;
import sammich.common.Numbers;
import sammich.common.Texts;
import sammich.product.Nutrients;
import sammich.product.Product;

/** Checks and calculates entries, see "Calculation rules" and "Log request" in docs/ARCHITECTURE.md. */
final class MealRules {

	private static final int MAX_ITEMS = 30;

	private static final int MIN_KEY_LENGTH = 8;

	private static final int MAX_KEY_LENGTH = 100;

	private static final int MAX_DESCRIPTION_LENGTH = 200;

	private static final int SCALE = 2;

	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private static final BigDecimal MAX_AMOUNT = new BigDecimal("10000");

	private static final BigDecimal MAX_ESTIMATED_KCAL = new BigDecimal("10000");

	private static final BigDecimal MAX_ESTIMATED_MACRO = new BigDecimal("1000");

	private static final Duration MAX_TIME_AHEAD = Duration.ofHours(24);

	/** Strict, because Java would otherwise read February 30 as February 28. */
	private static final DateTimeFormatter DATE_TIME = new DateTimeFormatterBuilder()
		.append(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
		.optionalStart()
		.appendOffsetId()
		.toFormatter()
		.withResolverStyle(ResolverStyle.STRICT);

	private MealRules() {
	}

	/** Checks everything that does not depend on the current time or on stored products. */
	static void check(MealInput input, List<InvalidField> errors) {
		String key = input.idempotencyKey();
		if (key != null) {
			if (Texts.length(key) < MIN_KEY_LENGTH || Texts.length(key) > MAX_KEY_LENGTH) {
				errors.add(new InvalidField("idempotencyKey",
						"must have " + MIN_KEY_LENGTH + " to " + MAX_KEY_LENGTH + " characters"));
			}
			if (!Texts.isStorable(key)) {
				errors.add(new InvalidField("idempotencyKey", "contains invalid characters"));
			}
		}
		List<ItemInput> items = input.items();
		if (items == null) {
			errors.add(new InvalidField("items", "is required"));
			return;
		}
		if (items.isEmpty() || items.size() > MAX_ITEMS) {
			errors.add(new InvalidField("items", "must have 1 to " + MAX_ITEMS + " items"));
		}
		for (int i = 0; i < items.size(); i++) {
			checkItem(path(i), items.get(i), errors);
		}
	}

	static String path(int index) {
		return "items[" + index + "]";
	}

	/** Returns null if the text is not a date and time or is outside the allowed range. */
	static Instant eatenAt(String text, DayCalendar calendar, Instant now, List<InvalidField> errors) {
		Instant instant;
		try {
			TemporalAccessor time = DATE_TIME.parseBest(text, OffsetDateTime::from, LocalDateTime::from);
			instant = (time instanceof OffsetDateTime withOffset) ? withOffset.toInstant()
					: calendar.instantOf((LocalDateTime) time);
		}
		catch (DateTimeException ex) {
			errors.add(new InvalidField("eatenAt",
					"must be a valid date and time such as 2026-12-29T08:15:00 or 2026-12-29T08:15:00+01:00"));
			return null;
		}
		if (instant.isAfter(now.plus(MAX_TIME_AHEAD))) {
			errors.add(new InvalidField("eatenAt", "must not be more than 24 hours in the future"));
			return null;
		}
		if (calendar.dayOf(instant).isBefore(DayService.MIN_DATE)) {
			errors.add(new InvalidField("eatenAt", "must not be before " + DayService.MIN_DATE));
			return null;
		}
		return instant;
	}

	/**
	 * Copies the product's values, so later changes to it do not matter. Returns null if the amount
	 * does not fit the product.
	 *
	 * @param item already checked, with a product
	 */
	static NewEntry productEntry(String path, ItemInput item, Product product, List<InvalidField> errors) {
		BigDecimal amount = round(item.amount());
		if (item.unit() == Unit.SERVING) {
			if (product.servingSize() == null) {
				errors.add(new InvalidField(path + ".unit", "must be BASE, because the product has no serving size"));
				return null;
			}
			amount = round(amount.multiply(product.servingSize()));
			if (amount.signum() <= 0 || amount.compareTo(MAX_AMOUNT) > 0) {
				errors.add(new InvalidField(path + ".amount",
						"must result in at least 0.01 and at most " + MAX_AMOUNT.toPlainString() + " g or ml"));
				return null;
			}
		}
		Nutrients values = product.per100();
		Totals per100 = new Totals(values.kcal(), values.protein(), values.carbs(), values.fat());
		String name = (product.brand() != null) ? product.name() + " (" + product.brand() + ")" : product.name();
		return new NewEntry(product.id(), name, product.basis(), amount, per100, totals(per100, amount));
	}

	/** @param estimate already checked */
	static NewEntry estimatedEntry(EstimateInput estimate) {
		return new NewEntry(null, Texts.trim(estimate.description()), null, null, null,
				new Totals(round(estimate.kcal()), round(estimate.protein()), round(estimate.carbs()),
						round(estimate.fat())));
	}

	/** @param amount in g or ml */
	static Totals totals(Totals per100, BigDecimal amount) {
		return new Totals(total(per100.kcal(), amount), total(per100.protein(), amount),
				total(per100.carbs(), amount), total(per100.fat(), amount));
	}

	private static BigDecimal total(BigDecimal per100, BigDecimal amount) {
		return per100.multiply(amount).divide(HUNDRED, SCALE, RoundingMode.HALF_UP);
	}

	private static void checkItem(String path, ItemInput item, List<InvalidField> errors) {
		if (item == null) {
			errors.add(new InvalidField(path, "is required"));
			return;
		}
		if (item.estimate() != null) {
			if (item.productId() != null) {
				errors.add(new InvalidField(path, "must have either productId or estimate, not both"));
			}
			else {
				if (item.amount() != null) {
					errors.add(new InvalidField(path + ".amount", "is not allowed for estimates"));
				}
				if (item.unit() != null) {
					errors.add(new InvalidField(path + ".unit", "is not allowed for estimates"));
				}
			}
			checkEstimate(path + ".estimate", item.estimate(), errors);
			return;
		}
		if (item.productId() == null) {
			errors.add(new InvalidField(path + ".productId", "is required if there is no estimate"));
		}
		checkAmount(path + ".amount", item, errors);
	}

	/** The limit in g or ml of a number of servings can only be checked with the product. */
	private static void checkAmount(String field, ItemInput item, List<InvalidField> errors) {
		BigDecimal amount = item.amount();
		if (amount == null) {
			errors.add(new InvalidField(field, "is required"));
		}
		else if (!Numbers.hasAllowedDigits(amount)) {
			errors.add(new InvalidField(field, Numbers.TOO_MANY_DIGITS));
		}
		else if (round(amount).signum() <= 0) {
			errors.add(new InvalidField(field, "must be at least 0.01"));
		}
		else if (item.unit() != Unit.SERVING && round(amount).compareTo(MAX_AMOUNT) > 0) {
			errors.add(new InvalidField(field, "must be at most " + MAX_AMOUNT.toPlainString() + " g or ml"));
		}
	}

	private static void checkEstimate(String path, EstimateInput estimate, List<InvalidField> errors) {
		String description = Texts.trim(estimate.description());
		if (description == null || description.isEmpty()) {
			errors.add(new InvalidField(path + ".description", "is required"));
		}
		else {
			if (Texts.length(description) > MAX_DESCRIPTION_LENGTH) {
				errors.add(new InvalidField(path + ".description",
						"must have at most " + MAX_DESCRIPTION_LENGTH + " characters"));
			}
			if (!Texts.isStorable(description)) {
				errors.add(new InvalidField(path + ".description", "contains invalid characters"));
			}
		}
		checkEstimatedValue(path + ".kcal", estimate.kcal(), MAX_ESTIMATED_KCAL, errors);
		checkEstimatedValue(path + ".protein", estimate.protein(), MAX_ESTIMATED_MACRO, errors);
		checkEstimatedValue(path + ".carbs", estimate.carbs(), MAX_ESTIMATED_MACRO, errors);
		checkEstimatedValue(path + ".fat", estimate.fat(), MAX_ESTIMATED_MACRO, errors);
	}

	private static void checkEstimatedValue(String field, BigDecimal value, BigDecimal max,
			List<InvalidField> errors) {
		if (value == null) {
			errors.add(new InvalidField(field, "is required"));
		}
		else if (!Numbers.hasAllowedDigits(value)) {
			errors.add(new InvalidField(field, Numbers.TOO_MANY_DIGITS));
		}
		else if (round(value).signum() < 0 || round(value).compareTo(max) > 0) {
			errors.add(new InvalidField(field, "must be between 0 and " + max.toPlainString()));
		}
	}

	private static BigDecimal round(BigDecimal value) {
		return value.setScale(SCALE, RoundingMode.HALF_UP);
	}

}
