package sammich.meal;

import java.time.Clock;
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
import sammich.meal.EntryQueries.DeletedEntry;
import sammich.meal.EntryQueries.StoredEntry;
import sammich.product.Product;
import sammich.product.ProductService;

/** Corrects and deletes logged entries. Used by REST, and by the MCP tools later. */
@Service
public class EntryService {

	private final EntryQueries entries;

	private final DayService days;

	private final ProductService products;

	private final DayCalendar calendar;

	private final Clock clock;

	EntryService(EntryQueries entries, DayService days, ProductService products, DayCalendar calendar, Clock clock) {
		this.entries = entries;
		this.days = days;
		this.products = products;
		this.calendar = calendar;
		this.clock = clock;
	}

	/**
	 * Returns every error that can be found without the stored entry. Editing checks again, so
	 * calling this first is optional.
	 */
	public List<InvalidField> validate(EntryInput input) {
		List<InvalidField> errors = new ArrayList<>();
		check(input, errors);
		return errors;
	}

	/**
	 * Changes the given fields and keeps the others. The entry is locked before it is read, and the
	 * isolation level shows a call that waited what the other one has written, so simultaneous edits
	 * do not undo each other.
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public EditResult edit(UUID id, EntryInput input) {
		List<InvalidField> errors = new ArrayList<>();
		Instant requestedTime = check(input, errors);
		MealService.throwIfInvalid(errors);

		StoredEntry stored = this.entries.findAndLock(id).orElseThrow(EntryService::notFound);
		MealRules.checkKind(input, stored.values(), errors);
		MealService.throwIfInvalid(errors);
		EntryValues values = change(stored.values(), input, errors);
		MealService.throwIfInvalid(errors);

		Instant eatenAt = stored.eatenAt();
		LocalDate day = stored.localDate();
		if (requestedTime != null) {
			// PostgreSQL stores microseconds and would round up, possibly into the next day.
			eatenAt = requestedTime.truncatedTo(ChronoUnit.MICROS);
			day = this.calendar.dayOf(eatenAt);
		}
		Entry entry = this.entries.update(id, new StoredEntry(values, eatenAt, day),
				this.clock.instant().truncatedTo(ChronoUnit.MICROS));
		return new EditResult(entry, this.days.summary(day));
	}

	/** The log call stays, so a retry of it does not store the entry again. */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public DeleteResult delete(UUID id) {
		DeletedEntry deleted = this.entries.delete(id).orElseThrow(EntryService::notFound);
		return new DeleteResult(deleted.entry(), this.days.summary(deleted.localDate()));
	}

	private EntryValues change(EntryValues entry, EntryInput input, List<InvalidField> errors) {
		if (input.estimate() != null) {
			return MealRules.estimatedEntry(input.estimate());
		}
		if (input.amount() != null) {
			Product product = (input.unit() == Unit.SERVING) ? this.products.get(entry.productId()) : null;
			return MealRules.withAmount(entry, input, product, errors);
		}
		return entry;
	}

	/** Returns the requested time, or null if there is none or it is invalid. */
	private Instant check(EntryInput input, List<InvalidField> errors) {
		Instant eatenAt = (input.eatenAt() != null)
				? MealRules.eatenAt(input.eatenAt(), this.calendar, this.clock.instant(), errors) : null;
		MealRules.check(input, errors);
		return eatenAt;
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Entry not found.");
	}

}
