package sammich.meal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import sammich.common.DayCalendar;
import sammich.common.InvalidField;
import sammich.common.NotFoundException;
import sammich.common.ValidationException;
import sammich.meal.MealLogQueries.StoredLog;
import sammich.product.Product;
import sammich.product.ProductService;

/** Logs meals. Used by REST, and by the MCP tools later. */
@Service
public class MealService {

	private static final Duration DUPLICATE_WINDOW = Duration.ofMinutes(10);

	private final MealLogQueries logs;

	private final DayQueries entries;

	private final DayService days;

	private final ProductService products;

	private final DayCalendar calendar;

	private final Clock clock;

	MealService(MealLogQueries logs, DayQueries entries, DayService days, ProductService products,
			DayCalendar calendar, Clock clock) {
		this.logs = logs;
		this.entries = entries;
		this.days = days;
		this.products = products;
		this.calendar = calendar;
		this.clock = clock;
	}

	/**
	 * Returns every error that can be found without the stored products. Logging checks again, so
	 * calling this first is optional.
	 */
	public List<InvalidField> validate(MealInput input) {
		List<InvalidField> errors = new ArrayList<>();
		check(input, this.clock.instant(), errors);
		return errors;
	}

	/**
	 * Stores all items or nothing. The key is claimed before the products are read, so a replay does
	 * not depend on them, and an error afterwards releases the key again. The isolation level lets a
	 * call that waited for another one with the same key see its result.
	 *
	 * @param accessTokenId ID of the credential that logs the meal
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public LogResult log(MealInput input, UUID accessTokenId) {
		// PostgreSQL stores microseconds and would round up, possibly into the next day.
		Instant now = this.clock.instant().truncatedTo(ChronoUnit.MICROS);
		List<InvalidField> errors = new ArrayList<>();
		Instant requestedTime = check(input, now, errors);
		throwIfInvalid(errors);

		UUID id = UUID.randomUUID();
		String hash = RequestHash.of(input.items(), requestedTime);
		if (!this.logs.insertLog(id, input.idempotencyKey(), hash, accessTokenId, now)) {
			return replay(this.logs.findByKey(input.idempotencyKey()), hash, requestedTime);
		}

		List<EntryValues> newEntries = toEntries(input.items());
		Instant eatenAt = (requestedTime != null) ? requestedTime.truncatedTo(ChronoUnit.MICROS) : now;
		LocalDate day = this.calendar.dayOf(eatenAt);
		for (int i = 0; i < newEntries.size(); i++) {
			// One microsecond apart, which keeps the order of the request.
			this.logs.insertEntry(id, newEntries.get(i), eatenAt, day, now.plus(i, ChronoUnit.MICROS));
		}
		UUID duplicate = this.logs.findDuplicate(id, hash, now.minus(DUPLICATE_WINDOW)).orElse(null);
		return new LogResult.Logged(id, false, duplicate, this.entries.findEntriesOfMeal(id), this.days.summary(day));
	}

	/** Logs without a credential. Not public, so that REST and MCP cannot forget theirs. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	LogResult log(MealInput input) {
		return log(input, null);
	}

	private LogResult replay(StoredLog original, String hash, Instant requestedTime) {
		if (!original.requestHash().equals(hash)) {
			return new LogResult.KeyConflict();
		}
		// Not taken from the entries, because they may have been moved or deleted.
		LocalDate day = this.calendar.dayOf((requestedTime != null) ? requestedTime : original.createdAt());
		return new LogResult.Logged(original.id(), true, null, this.entries.findEntriesOfMeal(original.id()),
				this.days.summary(day));
	}

	private List<EntryValues> toEntries(List<ItemInput> items) {
		List<InvalidField> errors = new ArrayList<>();
		List<EntryValues> newEntries = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			ItemInput item = items.get(i);
			if (item.estimate() != null) {
				newEntries.add(MealRules.estimatedEntry(item.estimate()));
				continue;
			}
			try {
				Product product = this.products.get(item.productId());
				newEntries.add(MealRules.productEntry(MealRules.path(i), item, product, errors));
			}
			catch (NotFoundException ex) {
				errors.add(new InvalidField(MealRules.path(i) + ".productId", "is not a known product"));
			}
		}
		throwIfInvalid(errors);
		return newEntries;
	}

	/** Returns the requested time, or null if there is none or it is invalid. */
	private Instant check(MealInput input, Instant now, List<InvalidField> errors) {
		Instant eatenAt = (input.eatenAt() != null) ? MealRules.eatenAt(input.eatenAt(), this.calendar, now, errors)
				: null;
		MealRules.check(input, errors);
		return eatenAt;
	}

	static void throwIfInvalid(List<InvalidField> errors) {
		if (!errors.isEmpty()) {
			throw new ValidationException(errors);
		}
	}

}
